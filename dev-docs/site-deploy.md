# Publishing the site

dev.terrible.fail/heydrun is the home page, the guides (`docs/`, and `docs/dev/` for dev builds)
and the script catalogue (`scripts/`). `tools/site/deploy.sh` builds all three. The
[site workflow](../.github/workflows/site.yml) runs it on each push to main or dev that changes the
guides or the builder, once a day for the catalogue, and when started by hand.

## How it reaches the server

The workflow signs in as `heydrun-deploy`, an account that can do one thing: run
`tools/site/receive.sh`, which reads the built site, unpacks it into `/srv/heydrun-site/`, and
switches the `current` link to it at once. The key is limited to that command in
`authorized_keys`, with no shell, forwarding or terminal, so a leaked key can only replace the site.
The web server serves `/var/www/dev.terrible.fail/heydrun`, a link to `/srv/heydrun-site/current`.

The key is made on the server and sent straight to GitHub as the `SITE_DEPLOY_KEY` secret, never
saved anywhere else; the server's host key is the `SITE_KNOWN_HOSTS` secret, so the workflow trusts
that server only.

## Setting it up

Copy the receive script up, `scp tools/site/receive.sh root@kuupiaq.social:/tmp/`, then on the
server, as root, once:

```sh
# The account, with no password, and its folder.
useradd --system --create-home --home-dir /srv/heydrun-deploy --shell /bin/sh heydrun-deploy
passwd -l heydrun-deploy
install -d -o heydrun-deploy -g heydrun-deploy -m 755 /srv/heydrun-site

# The receive script, owned by root so the account can't change it.
install -o root -g root -m 755 /tmp/receive.sh /usr/local/bin/heydrun-site-receive

# Today's site as the first copy, then the web folder as a link to whichever is current.
cp -a /var/www/dev.terrible.fail/heydrun /srv/heydrun-site/site.initial
chown -R heydrun-deploy:heydrun-deploy /srv/heydrun-site/site.initial
ln -sfn /srv/heydrun-site/site.initial /srv/heydrun-site/current
mv /var/www/dev.terrible.fail/heydrun /var/www/dev.terrible.fail/heydrun.before-link
ln -s /srv/heydrun-site/current /var/www/dev.terrible.fail/heydrun

# Its key, made here, allowed to run the receive script and nothing else.
install -d -o heydrun-deploy -g heydrun-deploy -m 700 /srv/heydrun-deploy/.ssh
ssh-keygen -t ed25519 -N '' -C 'heydrun site workflow' -f /root/heydrun-deploy-key
printf 'command="/usr/local/bin/heydrun-site-receive",restrict %s\n' "$(cat /root/heydrun-deploy-key.pub)" \
    > /srv/heydrun-deploy/.ssh/authorized_keys
chown heydrun-deploy:heydrun-deploy /srv/heydrun-deploy/.ssh/authorized_keys
chmod 600 /srv/heydrun-deploy/.ssh/authorized_keys
```

Check the web server follows the link (nginx does by default), then remove
`/var/www/dev.terrible.fail/heydrun.before-link` once the site shows.

From a computer with the GitHub CLI signed in, send the key and the host key straight to the
repository's secrets, then delete the private key from the server:

```sh
ssh root@kuupiaq.social cat /root/heydrun-deploy-key | gh secret set SITE_DEPLOY_KEY -R CatsAreCool710/Heydrun
ssh root@kuupiaq.social 'ssh-keyscan -t ed25519 localhost 2>/dev/null | sed "s/^localhost/kuupiaq.social/"' \
    | gh secret set SITE_KNOWN_HOSTS -R CatsAreCool710/Heydrun
ssh root@kuupiaq.social rm /root/heydrun-deploy-key
```

Then start the workflow by hand once (`gh workflow run site.yml -R CatsAreCool710/Heydrun`) and
check the site.

## Replacing the key

Copy a changed receive script up and `install` it again as above. To replace the key, run the key
lines above again: a new key in `authorized_keys`, sent to `SITE_DEPLOY_KEY`, the
private half deleted. The old key stops working at once.

## By hand

Once the web folder is a link, publish by hand through the receive script too, as the workflow
does: `HEYDRUN_SITE_HOST=heydrun-deploy@kuupiaq.social HEYDRUN_SITE_RECEIVE=1 sh tools/site/deploy.sh`,
with the deploy key, or start the workflow. Plain `sh tools/site/deploy.sh`, as root, would put a
folder where the link is.
