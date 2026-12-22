#!/usr/bin/env bash
# Deploys one image tag to one environment on this VM, and rolls back if it doesn't
# become healthy. Lives in ~/flowlist/ next to compose.yml and the env files.
#
# GitHub Actions runs it over SSH. In ~/.ssh/authorized_keys each environment's key
# is locked to its own environment:
#   restrict,command="/home/ubuntu/flowlist/deploy.sh stage" ssh-ed25519 AAAA...
# Whatever the client asks to run ends up in SSH_ORIGINAL_COMMAND: treat it as untrusted.
set -euo pipefail

environment=${1:-}
tag=${SSH_ORIGINAL_COMMAND:-${2:-}}

[[ $environment =~ ^(stage|prod)$ ]] || { echo "Usage: deploy.sh stage|prod sha-<commit>" >&2; exit 2; }
[[ $tag =~ ^sha-[0-9a-f]{40}$ ]] || { echo "Refused: expected an image tag like sha-<full commit SHA>" >&2; exit 2; }

cd "$(dirname "$0")"
env_file=$environment.env
compose=(docker compose --project-name "flowlist-$environment" --env-file "$env_file")

# One deploy per environment at a time; the lock is released when the script exits
exec 9>".$environment.lock"
flock --nonblock 9 || { echo "Another $environment deploy is running" >&2; exit 1; }

# A shell variable overrides the env file, so the file keeps the last healthy tag
# until the new one has proven itself. If the pull fails, nothing has been touched.
echo "Deploying $tag to $environment"
IMAGE_TAG=$tag "${compose[@]}" pull --quiet

if IMAGE_TAG=$tag "${compose[@]}" up --detach --wait --wait-timeout 120; then
  sed --in-place "s/^IMAGE_TAG=.*/IMAGE_TAG=$tag/" "$env_file"
  echo "$environment now runs $tag"
else
  # Keep the logs on the VM: this output ends up in public GitHub Actions logs
  "${compose[@]}" logs --no-color --tail 200 > "$environment.failed.log" 2>&1 || true
  echo "$tag did not become healthy (logs on the VM: $environment.failed.log)" >&2
  echo "Rolling back to $(grep '^IMAGE_TAG=' "$env_file")" >&2
  "${compose[@]}" up --detach --wait --wait-timeout 120
  exit 1
fi
