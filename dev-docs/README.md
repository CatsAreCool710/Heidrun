# Heidrun for developers

These pages are for working on Heidrun itself. The guides for using it are in [docs](../docs/index.md), published at [dev.terrible.fail/heidrun/docs](https://dev.terrible.fail/heidrun/docs/).

- [Contributing](../CONTRIBUTING.md): reporting bugs, building, and what a change needs.
- [The accessibility kit](accessibility-kit.md): the shared parts Heidrun's screens are built from, and why each works the way it does.
- [Settings, history and logs](settings-history-logs.md): adding a setting or a settings page, the rules every page follows, and how the kept history and the text logs are stored.
- [Releasing](releasing.md): the dev and stable channels, version numbers, and how to publish a release.
- [Publishing the site](site-deploy.md): how the website reaches the server, and publishing it by hand.
- [+AGE handshake](age-handshake-spec.md), [+AGE wire format](age-wire-format.md) and [+AGM wire format](agm-wire-format.md): the encryption protocols, which began in HexDroid; +AGE is still shared with it.

The website's home page is at [dev.terrible.fail/heidrun](https://dev.terrible.fail/heidrun), written by `python tools/site/build.py --home`. The guides are built from `docs` and these developer docs by `python tools/site/build.py`, in two copies: the stable release's at [dev.terrible.fail/heidrun/docs](https://dev.terrible.fail/heidrun/docs/), built from `main`, and the dev builds' at [dev.terrible.fail/heidrun/docs/dev](https://dev.terrible.fail/heidrun/docs/dev/), built from `dev`. Each has these developer docs under Developers. The script catalogue at [dev.terrible.fail/heidrun/scripts](https://dev.terrible.fail/heidrun/scripts/) is built from [heidrun-scripts](https://github.com/CatsAreCool710/heidrun-scripts). The Site workflow builds it all from GitHub and publishes it; see [releasing](releasing.md#the-website) and [publishing the site](site-deploy.md).
