#!/bin/sh
# Builds the guides and publishes them: main's at the site's root, for the stable release, and
# dev's under dev/, for dev builds. Each is built from that branch as GitHub has it, so what's
# published matches what people have installed.
#
#     sh tools/site/deploy.sh
#
# HEYDRUN_SITE_HOST and HEYDRUN_SITE_PATH name the server and folder, by default
# root@kuupiaq.social and /var/www/dev.terrible.fail/heydrun. The new site is copied beside the
# old one and swapped in at once, so nobody is served half of it.
set -eu

host=${HEYDRUN_SITE_HOST:-root@kuupiaq.social}
dest=${HEYDRUN_SITE_PATH:-/var/www/dev.terrible.fail/heydrun}
root=$(git rev-parse --show-toplevel)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

git -C "$root" fetch -q origin main dev
for branch in main dev; do
    mkdir -p "$tmp/$branch"
    git -C "$root" archive "origin/$branch" docs dev-docs tools/site | tar -x -C "$tmp/$branch"
done

# main's builder first: it starts from an empty folder.
python "$tmp/main/tools/site/build.py" "$tmp/site" > /dev/null
python "$tmp/dev/tools/site/build.py" "$tmp/site/dev" --dev > /dev/null
echo "Built $(find "$tmp/site" -name index.html | wc -l) pages."

# The folder is filled in here, before the commands reach the server.
# shellcheck disable=SC2029
tar -C "$tmp/site" -cf - . | ssh "$host" "
    set -e
    rm -rf '$dest.new' '$dest.old'
    mkdir -p '$dest.new'
    tar -C '$dest.new' -xf -
    chown -R www-data:www-data '$dest.new'
    if [ -d '$dest' ]; then mv '$dest' '$dest.old'; fi
    mv '$dest.new' '$dest'
    rm -rf '$dest.old'
"
echo "Published to $host:$dest, with the dev guides under dev/."
