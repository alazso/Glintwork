#!/usr/bin/env bash
# Prints the paper-api version of the newest build of the newest Minecraft version Paper publishes, in any channel.
set -euo pipefail

agent="alazso/Glintwork CI (https://github.com/alazso/Glintwork)"
fill="https://fill.papermc.io/v3/projects/paper"
metadata="https://repo.papermc.io/repository/maven-public/io/papermc/paper/paper-api/maven-metadata.xml"

project=$(curl -fsS -A "$agent" "$fill")
version=$(jq -er '.versions | to_entries | max_by(.key | split(".") | map(tonumber)) | .value[0]' <<<"$project")
build=$(curl -fsS -A "$agent" "$fill/versions/$version/builds/latest" | jq -er '.id')
versions=$(curl -fsS -A "$agent" "$metadata")

pattern="^${version//./\\.}\\.build\\.${build}-[a-z]+$"
api=$(grep -o '<version>[^<]*</version>' <<<"$versions" | sed 's/<[^>]*>//g' | grep -E "$pattern" | tail -n 1 || true)
if [ -z "$api" ]; then
  echo "paper-api has no version for build $build of Paper $version" >&2
  exit 1
fi
echo "$api"
