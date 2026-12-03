#!/bin/sh
# Runs on the web server as the heidrun-deploy user, as the only command its SSH key may run (see
# dev-docs/site-deploy.md). Reads the built site as a tar on standard input, unpacks it beside the
# one being served, and switches to it at once, so nobody is served half of it; the old one is then
# removed. It writes nowhere but HEIDRUN_SITE_BASE, by default /srv/heidrun-site, and the web server
# serves its "current" link.
set -eu
umask 022

base=${HEIDRUN_SITE_BASE:-/srv/heidrun-site}
new="$base/site.$(date +%Y%m%d%H%M%S).$$"

mkdir "$new"
# No owners, permissions or links from the archive: only plain files and folders, readable by all.
if ! tar -C "$new" --no-same-owner --no-same-permissions -xf -; then
    rm -rf "$new"
    echo "The site didn't arrive whole; the one being served is unchanged." >&2
    exit 1
fi
find "$new" -type l -exec rm -f {} +
if [ ! -f "$new/index.html" ]; then
    rm -rf "$new"
    echo "The site has no index.html; the one being served is unchanged." >&2
    exit 1
fi

ln -sfn "$new" "$base/current.next"
mv -T "$base/current.next" "$base/current"

# Every older copy goes, now nothing serves it.
for old in "$base"/site.*; do
    [ "$old" = "$new" ] || rm -rf "$old"
done
echo "Published $(find "$new" -name index.html | wc -l) pages."
