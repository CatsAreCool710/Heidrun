# Publishing the site

dev.terrible.fail/heidrun is the home page, the guides (`docs/`, and `docs/dev/` for dev builds)
and the script catalogue (`scripts/`). `tools/site/deploy.sh` builds all three. The
[site workflow](../.github/workflows/site.yml) runs it on each push to main or dev that changes the
guides or the builder, once a day for the catalogue, and when started by hand.

## How it reaches the server

The workflow signs in as `heidrun-deploy`, an account that can do one thing: run
`tools/site/receive.sh`, which reads the built site, unpacks it into `/srv/heidrun-site/`, and
switches the `current` link to it at once. The key is limited to that command in
`authorized_keys`, with no shell, forwarding or terminal, so a leaked key can only replace the site.
The web server serves `/var/www/dev.terrible.fail/heidrun`, a link to `/srv/heidrun-site/current`.

The key is made on the server and sent straight to GitHub as the `SITE_DEPLOY_KEY` secret, never
saved anywhere else; the server's host key is the `SITE_KNOWN_HOSTS` secret, so the workflow trusts
that server only.

## Setting it up

Copy the receive script up, `scp tools/site/receive.sh root@kuupiaq.social:/tmp/`, then on the
server, as root, once:

```sh
# The account, with no password, and its folder.
useradd --system --create-home --home-dir /srv/heidrun-deploy --shell /bin/sh heidrun-deploy
passwd -l heidrun-deploy
install -d -o heidrun-deploy -g heidrun-deploy -m 755 /srv/heidrun-site

# The receive script, owned by root so the account can't change it.
install -o root -g root -m 755 /tmp/receive.sh /usr/local/bin/heidrun-site-receive

# Today's site as the first copy, then the web folder as a link to whichever is current.
cp -a /var/www/dev.terrible.fail/heidrun /srv/heidrun-site/site.initial
chown -R heidrun-deploy:heidrun-deploy /srv/heidrun-site/site.initial
ln -sfn /srv/heidrun-site/site.initial /srv/heidrun-site/current
mv /var/www/dev.terrible.fail/heidrun /var/www/dev.terrible.fail/heidrun.before-link
ln -s /srv/heidrun-site/current /var/www/dev.terrible.fail/heidrun

# Its key, made here, allowed to run the receive script and nothing else.
install -d -o heidrun-deploy -g heidrun-deploy -m 700 /srv/heidrun-deploy/.ssh
ssh-keygen -t ed25519 -N '' -C 'heidrun site workflow' -f /root/heidrun-deploy-key
printf 'command="/usr/local/bin/heidrun-site-receive",restrict %s\n' "$(cat /root/heidrun-deploy-key.pub)" \
    > /srv/heidrun-deploy/.ssh/authorized_keys
chown heidrun-deploy:heidrun-deploy /srv/heidrun-deploy/.ssh/authorized_keys
chmod 600 /srv/heidrun-deploy/.ssh/authorized_keys
```

Check the web server follows the link (nginx does by default), then remove
`/var/www/dev.terrible.fail/heidrun.before-link` once the site shows.

From a computer with the GitHub CLI signed in, send the key and the host key straight to the
repository's secrets, then delete the private key from the server:

```sh
ssh root@kuupiaq.social cat /root/heidrun-deploy-key | gh secret set SITE_DEPLOY_KEY -R CatsAreCool710/Heidrun
ssh root@kuupiaq.social 'ssh-keyscan -t ed25519 localhost 2>/dev/null | sed "s/^localhost/kuupiaq.social/"' \
    | gh secret set SITE_KNOWN_HOSTS -R CatsAreCool710/Heidrun
ssh root@kuupiaq.social rm /root/heidrun-deploy-key
```

Then start the workflow by hand once (`gh workflow run site.yml -R CatsAreCool710/Heidrun`) and
check the site.

## Replacing the key

Copy a changed receive script up and `install` it again as above. To replace the key, run the key
lines above again: a new key in `authorized_keys`, sent to `SITE_DEPLOY_KEY`, the
private half deleted. The old key stops working at once.

## By hand

Once the web folder is a link, publish by hand through the receive script too, as the workflow
does: `HEIDRUN_SITE_HOST=heidrun-deploy@kuupiaq.social HEIDRUN_SITE_RECEIVE=1 sh tools/site/deploy.sh`,
with the deploy key, or start the workflow. Plain `sh tools/site/deploy.sh`, as root, would put a
folder where the link is.
