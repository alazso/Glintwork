#!/usr/bin/env bash
set -u

excludes=(
  --exclude-dir=.git --exclude-dir=build --exclude-dir=.gradle --exclude-dir=.kotlin
  --exclude-dir=run --exclude-dir=logs --exclude-dir=enchantment-research
  --exclude='*.jar' --exclude='*.png' --exclude='*.gif' --exclude=ENCHANTMENT_COMPETITOR_RESEARCH.md
)
code=(--include='*.java' --include='*.kt' --include='*.kts')
config=("${code[@]}" --include='*.yml' --include='*.yaml' --include='*.json' --include='*.toml' --include='*.properties')
dashes=$'\xe2\x80\x93\|\xe2\x80\x94'
typography=$'\xe2\x80\x9c\|\xe2\x80\x9d\|\xe2\x80\x98\|\xe2\x80\x99\|\xe2\x80\xa6'
failed=0

report() {
  if [ -n "$2" ]; then
    printf '%s:\n%s\n' "$1" "$2"
    failed=1
  fi
}

report "Em or en dash in a file" "$(grep -rnI "${excludes[@]}" "$dashes" .)"
report "Em or en dash in a file name" "$(git -c core.quotePath=false ls-files 2>/dev/null | grep "$dashes")"
report "Typographic quote or ellipsis in code or config" "$(grep -rnI "${config[@]}" "${excludes[@]}" "$typography" .)"
report "TODO without an issue number" "$(grep -rnE "${code[@]}" "${excludes[@]}" '//\s*(TODO|FIXME|XXX)\b' . | grep -vE '\(#[0-9]+\)')"
report "Section marker comment" "$(grep -rnE "${code[@]}" "${excludes[@]}" '//\s*-{3,}|//\s*={3,}|/\*\s*-{3,}' .)"
report "Comment narrating a change" "$(grep -rniE "${code[@]}" "${excludes[@]}" '//.*\b(added|removed|changed|fixed|refactored|moved) (for|in|by|to fix)\b' .)"
report "Bukkit scheduler call" "$(grep -rnE "${code[@]}" "${excludes[@]}" '(Bukkit|[sS]erver(\(\))?)\.getScheduler\(\)|BukkitRunnable|BukkitScheduler' .)"

exit "$failed"
