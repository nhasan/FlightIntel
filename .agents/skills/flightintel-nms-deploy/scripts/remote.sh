#!/usr/bin/env bash
# Stream the helper to the existing host. SSH joins arguments into a shell command.
set -euo pipefail
for arg in "$@"; do
    if [[ ! "$arg" =~ ^[a-zA-Z0-9_.:-]+$ ]]; then
        echo 'Expected only flags, version, IDs and digests.' >&2
        exit 2
    fi
done
if [[ $# == 0 ]]; then
    set -- status
fi
folder=$(cd -- "$(dirname -- "$0")" && pwd)
exec ssh -T -o BatchMode=yes -o StrictHostKeyChecking=yes -o ConnectTimeout=8 \
    api.flightintel.com "cd ~/sw/containers && python3 -I - $*" < "$folder/server.py"
