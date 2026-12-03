#!/bin/sh
# Builds the site and publishes it: a home page at its root; the guides under docs/, main's for
# the stable release and dev's under docs/dev/ for dev builds, each built from that branch as GitHub
# has it, so what's published matches what people have installed; and the script catalogue under
# scripts/, built from heidrun-scripts' main branch, which Heidrun installs scripts from. The guides'
# old addresses, before they moved into docs/, send people on.
#
#     sh tools/site/deploy.sh
#
# HEIDRUN_SITE_HOST and HEIDRUN_SITE_PATH name the server and folder, by default
# root@kuupiaq.social and /var/www/dev.terrible.fail/heidrun. The new site is copied beside the
# old one and swapped in at once, so nobody is served half of it.
#
# With HEIDRUN_SITE_RECEIVE=1, as the site workflow runs it, the site is only sent: the host is
# the heidrun-deploy account, whose key runs nothing but tools/site/receive.sh on the server, which
# does the swapping (see dev-docs/site-deploy.md).
set -eu

host=${HEIDRUN_SITE_HOST:-root@kuupiaq.social}
dest=${HEIDRUN_SITE_PATH:-/var/www/dev.terrible.fail/heidrun}
root=$(git rev-parse --show-toplevel)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

git -C "$root" fetch -q origin main dev
for branch in main dev; do
    mkdir -p "$tmp/$branch"
    git -C "$root" archive "origin/$branch" docs dev-docs tools/site branding | tar -x -C "$tmp/$branch"
done

# The guides, main's first, as each builder starts its folder empty; then the home page, which
# dev's builder writes until a release brings it to main; then the script catalogue.
python "$tmp/main/tools/site/build.py" "$tmp/site/docs" > /dev/null
python "$tmp/dev/tools/site/build.py" "$tmp/site/docs/dev" --dev --site-root ../../ > /dev/null
python "$tmp/dev/tools/site/build.py" --home "$tmp/site"
scripts_repo=${HEIDRUN_SCRIPTS_REPO:-https://github.com/CatsAreCool710/heidrun-scripts}
git clone -q --depth 1 "$scripts_repo" "$tmp/scripts"
python "$tmp/scripts/tools/heidrun_scripts.py" build "$tmp/site/scripts" --css-href ../style.css --home ../
echo "Built $(find "$tmp/site" -name index.html | wc -l) pages."

if [ "${HEIDRUN_SITE_RECEIVE:-}" = 1 ]; then
    tar -C "$tmp/site" -cf - . | ssh "$host"
    echo "Sent to $host, which publishes it."
    exit 0
fi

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
echo "Published to $host:$dest: the guides under docs/, the dev guides under docs/dev/, and the scripts under scripts/."
