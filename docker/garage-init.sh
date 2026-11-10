#!/bin/sh
set -eu

G="/garage -c /etc/garage.toml"

echo "Waiting for Garage RPC..."
i=0
while [ "$i" -lt 40 ]; do
  if $G status >/dev/null 2>&1; then
    break
  fi
  i=$((i + 1))
  sleep 2
done

$G status >/dev/null

if $G status 2>&1 | grep -q "NO ROLE ASSIGNED"; then
  NODE_ID=$($G node id -q | cut -c1-16)
  $G layout assign "$NODE_ID" -z local -c 1G
  $G layout apply --version 1
fi

$G key import --yes -n catalog-app \
  GKaaaaaaaaaaaaaaaaaaaaaa \
  0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef || true

$G bucket create catalog-public || true
$G bucket create catalog-private || true
$G bucket allow --read --write --owner catalog-public --key catalog-app || true
$G bucket allow --read --write --owner catalog-private --key catalog-app || true
$G bucket website --allow catalog-public || true

echo "Garage buckets and key are ready."
