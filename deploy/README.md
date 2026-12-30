# Deploy runbook

Flowlist runs on a single arm64 Linux VM as three Compose projects, behind a
Cloudflare Tunnel:

| Project | Hostname | Bound to |
|---|---|---|
| `flowlist-prod` | `api.flowlist.link` | `127.0.0.1:8081` |
| `flowlist-stage` | `api-stage.flowlist.link` | `127.0.0.1:8082` |
| `edge` (cloudflared) | (tunnel, outbound only) | host network |

Only SSH (22) is reachable on the public IP. Real env files live only on the VM
in `~/flowlist/`; git holds `*.env.example` only. `flowlist-vm` below is an SSH
alias (or use `ubuntu@<public-ip>`).

## 1. Check the VM's hardening

```sh
# -T: print the effective sshd config (after all drop-in files are applied)
# grep -E: extended regex, -i: case-insensitive
sudo sshd -T | grep -Ei '^(passwordauthentication|kbdinteractiveauthentication|permitrootlogin|pubkeyauthentication) '

# -S INPUT: print the INPUT chain's rules in the same syntax used to create them
sudo iptables -S INPUT            # expect: ACCEPT for 22 and related, then REJECT

systemctl is-active unattended-upgrades fail2ban
swapon --show                     # active swap files/partitions
docker compose version
```

Expect `passwordauthentication no`, `kbdinteractiveauthentication no`,
`permitrootlogin no` or `prohibit-password` (key-only). To tighten, add `/etc/ssh/sshd_config.d/99-flowlist.conf`:

```
PasswordAuthentication no
KbdInteractiveAuthentication no
PermitRootLogin no
```

Then `sudo sshd -t && sudo systemctl restart ssh` (`-t`: test the config,
exit non-zero on errors, so a typo can't lock you out). Before closing the
current session, check that a **second** SSH session still logs in.

If the VM image already ships its own iptables rules (`/etc/iptables/rules.v4`),
keep them rather than adding `ufw` on top. The cloud provider's network firewall
should allow ingress only on TCP 22 (plus ICMP).

## 2. Copy the config to the VM

From the repo root on the laptop:

```sh
# mkdir -p (--parents): create parent dirs too, no error if they already exist
ssh flowlist-vm 'mkdir --parents ~/flowlist/edge'
scp deploy/compose.yml deploy/prod.env.example deploy/stage.env.example flowlist-vm:~/flowlist/
scp deploy/edge/compose.yml deploy/edge/.env.example flowlist-vm:~/flowlist/edge/
# cp --no-clobber: never overwrite an existing (possibly edited) env file
ssh flowlist-vm 'cd ~/flowlist && cp --no-clobber prod.env.example prod.env && cp --no-clobber stage.env.example stage.env'
```

## 3. Pick the first image

CI publishes every commit on `main` as `ghcr.io/oscarb/flowlist-backend:sha-<full commit SHA>`.
The image is public, so the VM needs no registry login. On the VM, edit
`prod.env` and `stage.env`: set `IMAGE=ghcr.io/oscarb/flowlist-backend` and
`IMAGE_TAG` to a published tag. After that `deploy.sh` keeps `IMAGE_TAG` up to date.

## 4. Start prod and stage

On the VM:

```sh
cd ~/flowlist
# --project-name: groups containers/networks under this name (= separate environment)
# --env-file: where ${VARS} in compose.yml are read from
# up --detach: create and start in the background
docker compose --project-name flowlist-prod  --env-file prod.env  up --detach
docker compose --project-name flowlist-stage --env-file stage.env up --detach

# --format: Go template choosing which columns to print
docker ps --format '{{.Names}}  {{.Ports}}  {{.Status}}'   # both "(healthy)" after ~30-60 s
# curl -s (--silent): no progress bar
curl --silent localhost:8081/actuator/health      # {"status":"UP",...}
curl --silent localhost:8082/actuator/info        # "environment":"stage"
```

## 5. Cloudflare Tunnel

The dashboard wizard waits for the tunnel to connect before it lets you add
routes, so the order is: create the tunnel, start cloudflared on the VM, then
add the routes.

**a. Create the tunnel.** In the Cloudflare dashboard: Networking → Tunnels
(or search for "tunnel"). Create a **Cloudflared** tunnel named `flowlist-vm`.
Under the operating system, pick Docker; it shows a
`docker run ... --token <TOKEN>` command. Copy only the token (the `eyJ...`
string). Leave the page open on "Waiting for your Tunnel to connect".

**b. Start cloudflared on the VM.** Type the token yourself (it never goes in
git or chat):

```sh
cd ~/flowlist/edge
# install --mode=600 /dev/null .env: create an empty .env readable only by you,
# *before* the secret is written, so it's never world-readable
install --mode=600 /dev/null .env
# read -r: take backslashes literally; -s: silent, don't echo what you paste.
# The token never appears on a command line, so it stays out of shell history
# and the process list. Paste it, then press Enter.
read -rs TOKEN && echo "TUNNEL_TOKEN=$TOKEN" > .env && unset TOKEN
docker compose --project-name edge up --detach
# 2>&1: cloudflared logs to stderr; merge it into stdout so grep sees it
# grep -i: case-insensitive
docker logs edge-cloudflared-1 2>&1 | grep -i 'registered tunnel connection'
```

Expect up to four "Registered tunnel connection" lines (cloudflared keeps
redundant connections to several Cloudflare data centers). The dashboard now
shows the tunnel as connected; click **Continue**.

**c. Add the routes.** On the tunnel's **Routes** tab: **Add route** →
**Published application** (not Private hostname or Private CIDR, which are for
WARP-enrolled devices only). Leave Path and the additional settings at their
defaults:

| Subdomain | Domain | Service URL |
|---|---|---|
| `api` | `flowlist.link` | `http://localhost:8081` |
| `api-stage` | `flowlist.link` | `http://localhost:8082` |

Plain `http://` is correct: the hop from cloudflared to the app never leaves the
VM. Use one subdomain level only (`api-stage`, not `api.stage`): multi-level
subdomains need Cloudflare's paid Advanced Certificate Manager. Cloudflare
creates the proxied DNS records itself; delete any existing `api`/`api-stage`
record first.

## 6. Verify from the outside

From the laptop:

```sh
curl --silent https://api.flowlist.link/actuator/health
curl --silent https://api-stage.flowlist.link/actuator/info
# nc (netcat, macOS): -v verbose, -z only check if the port is open (send no data),
# -G 5: give up connecting after 5 seconds
nc -v -z -G 5 <public-ip> 8081   # must fail (timeout or refused)
nc -v -z -G 5 <public-ip> 8082   # must fail
```

## 7. Deploy script

`deploy.sh` pulls an image, starts it and waits until it's healthy. If it isn't,
the previous version is started again and the failed container's logs are kept in
`~/flowlist/<environment>.failed.log`. Re-copy it when it changes, it isn't deployed by CI:

```sh
# -p: keep the file's permissions, so the script stays executable
scp -p deploy/deploy.sh flowlist-vm:~/flowlist/
ssh flowlist-vm './flowlist/deploy.sh stage sha-<full-commit-sha>'
```

Rolling back by hand is the same command with an older tag.

**SSH key for CI.** One key per environment, which can only run this script for that
environment. On the laptop:

```sh
# -t ed25519: key type; -N '': no passphrase, since CI can't type one
# -C: comment, to recognise the key later; -f: output file
ssh-keygen -t ed25519 -N '' -C github-actions-stage -f ~/.ssh/flowlist-deploy-stage

# restrict: no port forwarding, agent forwarding or terminal
# command="...": always run this, whatever the client asks for
echo "restrict,command=\"/home/ubuntu/flowlist/deploy.sh stage\" $(cat ~/.ssh/flowlist-deploy-stage.pub)" \
  | ssh flowlist-vm 'cat >> ~/.ssh/authorized_keys'

# -i: use this key; -o IdentitiesOnly=yes: and no other key from the SSH agent
ssh -i ~/.ssh/flowlist-deploy-stage -o IdentitiesOnly=yes flowlist-vm whoami   # must be refused
ssh -i ~/.ssh/flowlist-deploy-stage -o IdentitiesOnly=yes flowlist-vm sha-<full-commit-sha>
```

## 8. GitHub environments

Both deploys run `.github/workflows/deploy.yml`, which reads everything specific
to one installation from the GitHub environment `stage` or `prod` (Settings →
Environments), so a fork only has to set its own. Each environment has its own
copy of these, with its own SSH key from section 7:

| Name | Kind | Value |
|---|---|---|
| `DEPLOY_SSH_KEY` | secret | Private key from section 7 |
| `DEPLOY_HOST` | secret | The VM's address |
| `DEPLOY_KNOWN_HOSTS` | secret | The VM's `known_hosts` entry |
| `BASE_URL` | variable | Public URL of the environment, no trailing slash |
| `CF_ACCESS_CLIENT_ID` | secret | Stage only: Access service token's Client ID (section 9) |
| `CF_ACCESS_CLIENT_SECRET` | secret | Stage only: Access service token's Client Secret (section 9) |

Set them with the GitHub CLI, once per environment (`--env stage` or `--env prod`).
`gh secret set` reads the value from stdin, or asks for it with hidden input, so
it never appears on screen or in shell history:

```sh
# The environment's own private key from section 7
gh secret set DEPLOY_SSH_KEY --env prod < ~/.ssh/flowlist-deploy-prod

# Just the IP: no user (the workflow adds ubuntu@) and no port
printf '%s' '<public-ip>' | gh secret set DEPLOY_HOST --env prod

# -F: find the host in ~/.ssh/known_hosts; grep -v '^#' drops the "# Host found" line.
# The host must be written exactly as in DEPLOY_HOST, since SSH looks it up by that name.
# Hashed lines (|1|...) work too.
ssh-keygen -F '<public-ip>' | grep -v '^#' | gh secret set DEPLOY_KNOWN_HOSTS --env prod

gh variable set BASE_URL --env prod --body https://api.flowlist.link

gh secret list --env prod   # names and dates only, values are never shown
```

Protection rules:

| Environment | Deployment branches | Required reviewers |
|---|---|---|
| `stage` | `main` only | none: every push to `main` deploys |
| `prod` | `main` only | you ("Prevent self-review" off on a one-person repo) |

**Releasing to prod.** Each run on `main` deploys stage, then waits at "Deploy to
prod". Open the run in the Actions tab, choose **Review deployments**, tick
`prod` and approve. Prod then gets the exact image stage just verified. Runs you
don't approve stay waiting, and GitHub fails them after 30 days.

## 9. Cloudflare Access on stage

Stage is behind Cloudflare Access; prod is public. Access checks every request
at Cloudflare's edge, before it reaches the tunnel, so the app has no
stage-only auth code. `deploy.sh` and the container healthcheck use
`127.0.0.1` on the VM and never pass through Access.

| Policy | Action | Who |
|---|---|---|
| `oscar` | Allow | Your email, login with One-time PIN |
| `ci` | Service Auth | Service token `github-actions-stage` |

Order, so CI never fails in between: token, then the GitHub secrets, then the
workflow change, then the Access application.

**a. Login method.** Zero Trust → Integrations → Identity providers. If
**One-time PIN** isn't listed, add it (Add new identity provider → One-time PIN).

**b. Service token.** Zero Trust → Access controls → Service credentials →
Service Tokens → Create Service Token. Name `github-actions-stage`, duration
1 year. Paste the Client ID and Client Secret straight into the GitHub `stage`
environment (section 8). The secret is shown only once.

**c. Application.** Zero Trust → Access controls → Applications → Create new
application → Self-hosted and private → Add public hostname `api-stage.flowlist.link`.
Add both policies from the table, and only One-time PIN as the login method. Under the
additional settings, turn on **401 Response for Service Auth policies**: a
request without a valid token then gets 401 instead of a 302 to the login page.
(`curl --fail` treats a 302 as success.)

**d. Verify** from the laptop:

```sh
# --output /dev/null: drop the body; --write-out '%{http_code}': print only the status
curl --silent --output /dev/null --write-out '%{http_code}\n' https://api-stage.flowlist.link/actuator/info   # 401 (or 302/403)
curl --silent --output /dev/null --write-out '%{http_code}\n' https://api.flowlist.link/actuator/info         # 200, prod stays public
```

Then open `https://api-stage.flowlist.link/actuator/info` in a browser: an
email code screen, then the JSON. Finally re-run the latest CI run's
"Deploy to stage" job; its check step must pass.

**Rotating the token.** It expires after a year, and when it does, CI's check step
starts failing with 401. Before that: create a new token, update both GitHub
secrets, attach the new token to the `ci` policy, re-run CI, then delete the
old token. Check whether your plan offers an expiring-token notification (Cloudflare
dashboard → Notifications) and turn it on.

**Other clients.** Every machine client gets its own token and its own Service
Auth policy, so it can be revoked without breaking the others. That includes the
Android debug build later, which sends the token from an OkHttp interceptor.
That app must tell Access's 401 apart from the API's own 401 (expired JWT): only
refresh the JWT when the 401 has the API's JSON error body.

## 10. Postgres, Redis and RabbitMQ

Each environment runs its own three services from `compose.yml`, on the Compose
project's private network, with no published ports. The app reaches them by
service name. The services must be running before any app version that needs
them is deployed, or its health check fails and `deploy.sh` rolls back.

From the repo root on the laptop:

```sh
scp deploy/compose.yml deploy/prod.env.example deploy/stage.env.example flowlist-vm:~/flowlist/
```

On the VM, add the passwords once per environment. They never leave the VM.

```sh
cd ~/flowlist
for env in stage prod; do
  for name in DB_PASSWORD REDIS_PASSWORD RABBITMQ_PASSWORD; do
    # Skip a password that already exists: Postgres and RabbitMQ only read it on the first start
    grep --quiet "^$name=" "$env.env" || echo "$name=$(openssl rand -hex 32)" >> "$env.env"
  done
  chmod 600 "$env.env"
done

# Starts the new services, then recreates app with the new variables (still the same image).
# Prod is down for the app's restart, about 30-60 s.
docker compose --project-name flowlist-stage --env-file stage.env up --detach --wait
docker compose --project-name flowlist-prod  --env-file prod.env  up --detach --wait
docker ps --format '{{.Names}}  {{.Status}}'   # 8 containers, all "(healthy)"
```

Look inside:

```sh
docker compose --project-name flowlist-stage --env-file stage.env exec postgres psql --username flowlist
docker compose --project-name flowlist-stage --env-file stage.env exec rabbitmq rabbitmqctl list_queues
```

Changing a password later: the env file alone isn't enough, because Postgres and
RabbitMQ keep the one from their first start in their volume. Change it inside
first (`ALTER USER flowlist PASSWORD '...'` in psql, `rabbitmqctl change_password
flowlist '...'`), then in the env file, then `up --detach --wait`. Redis reads its
password on every start.

The data lives in the Docker volumes `flowlist-<env>_postgres-data` and
`flowlist-<env>_rabbitmq-data`. `down` keeps them; `down --volumes` deletes them.
No backups yet (planned by Phase 9, ADR-002).

## 11. Schema migrations

Flyway runs in the app at startup, before it serves traffic, so there is nothing to
run by hand. Each module owns its SQL in `<module>/src/main/resources/db/migration/<module>/`.
See what has been applied:

```sh
docker compose --project-name flowlist-stage --env-file stage.env exec postgres \
  psql --username flowlist --command 'SELECT version, description, installed_on, success FROM flyway_schema_history ORDER BY installed_rank'
```

- Never edit a migration that has been applied anywhere: the app won't start
  ("checksum mismatch"). Add a new file.
- A rollback restores the old image, not the old schema, so every migration must also
  work with the previous app version. Rename or drop in steps, over several deploys.

## 12. JWT secret

`JWT_SECRET` signs the access tokens. It must be in both env files before an app version
that needs it is deployed, or the app won't start and `deploy.sh` rolls back.

From the repo root on the laptop:

```sh
scp deploy/compose.yml flowlist-vm:~/flowlist/
```

On the VM:

```sh
cd ~/flowlist
for env in stage prod; do
  # A new value for each environment, and an existing one is kept
  grep --quiet '^JWT_SECRET=' "$env.env" || echo "JWT_SECRET=$(openssl rand -hex 32)" >> "$env.env"
done
grep --count '^JWT_SECRET=.' stage.env prod.env   # 1 for each file; doesn't print the secret

# Checks compose.yml with each env file without starting or printing anything
docker compose --project-name flowlist-stage --env-file stage.env config --quiet
docker compose --project-name flowlist-prod  --env-file prod.env  config --quiet
```

Nothing needs a restart: the next deploy recreates the app with the new variable.

To change the secret (at once if it leaks, because whoever has it can log in as anyone):
replace the line in the env file, then `up --detach --wait`. Access tokens stop working,
and the apps get new ones with their refresh token.

## 13. Login codes by email

The app sends login codes over SMTP through Resend (ADR-031). All four `MAIL_*` variables
must be in both env files before an app version that needs them is deployed, or the app
won't start and `deploy.sh` rolls back.

**a. Domains.** In Resend, add `mail.flowlist.link` (prod) and `mail-stage.flowlist.link`
(stage), region Ireland. Add the DNS records it shows for each to Cloudflare, exactly as
shown and as **DNS only** (grey cloud) where Cloudflare offers a proxy. Leave open and click
tracking off. Then add one DMARC record, which also covers the subdomains:

| Type | Name | Content |
|---|---|---|
| TXT | `_dmarc` | `v=DMARC1; p=none;` |

`p=none` only observes. Move to `p=quarantine` once emails from both environments pass.

**b. API keys.** One per environment, with **Sending access** and only that environment's
domain, so a leaked stage key can't send as prod.

**c. Env files.** From the repo root on the laptop:

```sh
scp deploy/compose.yml flowlist-vm:~/flowlist/
```

On the VM, paste this function first. It only defines the command:

```sh
cd ~/flowlist
add_mail_settings() {
  local env=$1 domain=$2 name=$3 key
  if grep --quiet '^MAIL_' "$env.env"; then echo "Already set, edit $env.env instead"; return 1; fi
  # -r: take backslashes literally; -s: don't show what you paste; -p: text to show first
  read -rsp "Resend API key for $env: " key; echo
  [[ $key == re_* ]] || { echo "Not a Resend key, nothing saved"; return 1; }
  # Start on a new line even if the file doesn't end with one
  [[ -z $(tail -c 1 "$env.env") ]] || echo >> "$env.env"
  printf '%s\n' MAIL_HOST=smtp.resend.com MAIL_USERNAME=resend "MAIL_PASSWORD=$key" \
    "MAIL_FROM=$name <login@$domain.flowlist.link>" >> "$env.env"
  # Checks compose.yml with the env file without starting or printing anything
  docker compose --project-name "flowlist-$env" --env-file "$env.env" config --quiet && echo "$env is ready"
}
```

Then run these one at a time. Each asks for that environment's key:

```sh
add_mail_settings stage mail-stage 'Flowlist stage'
add_mail_settings prod mail 'Flowlist'
```

Nothing needs a restart: the next deploy recreates the app with the new variables.

**When a code doesn't arrive:** a 503 from `/api/auth/code` means sending failed, and the
app's log says why. After a 202, look for the email in Resend's dashboard. The free plan
allows 100 emails a day, for stage and prod together.

## Day-to-day

```sh
# logs --follow: keep streaming; --tail 100: start from the last 100 lines
docker compose --project-name flowlist-stage --env-file stage.env logs --follow --tail 100
docker compose --project-name flowlist-stage --env-file stage.env restart
# down: stop and remove the containers and network (images and env files stay)
docker compose --project-name flowlist-stage --env-file stage.env down
```
