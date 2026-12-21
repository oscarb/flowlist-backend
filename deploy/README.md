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

## 3. Ship the image (until CI does it in D.4)

Build on the laptop (arm64 Mac = same architecture as the VM) and stream it
over SSH. `docker save` writes the image as a tar stream; `docker load` reads it.

```sh
# --tag: name:tag for the built image; "." = build context is the repo root
docker build --tag flowlist:local .
# gzip / gunzip with no file argument: compress / decompress the stream in the pipe
docker save flowlist:local | gzip | ssh flowlist-vm 'gunzip | docker load'
```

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

## Day-to-day

```sh
# logs --follow: keep streaming; --tail 100: start from the last 100 lines
docker compose --project-name flowlist-stage --env-file stage.env logs --follow --tail 100
docker compose --project-name flowlist-stage --env-file stage.env restart
# down: stop and remove the containers and network (images and env files stay)
docker compose --project-name flowlist-stage --env-file stage.env down
```
