# Heydrun for developers

These pages are for working on Heydrun itself. The guides for using it are in [docs](../docs/index.md), published at [dev.terrible.fail/heydrun/docs](https://dev.terrible.fail/heydrun/docs/).

- [Contributing](../CONTRIBUTING.md): reporting bugs, building, and what a change needs.
- [The accessibility kit](accessibility-kit.md): the shared parts Heydrun's screens are built from, and why each works the way it does.
- [Settings, history and logs](settings-history-logs.md): adding a setting or a settings page, the rules every page follows, and how the kept history and the text logs are stored.
- [Releasing](releasing.md): the dev and stable channels, version numbers, and how to publish a release.
- [+AGE handshake](age-handshake-spec.md), [+AGE wire format](age-wire-format.md) and [+AGM wire format](agm-wire-format.md): the encryption protocols Heydrun shares with HexDroid.

The website's home page is at [dev.terrible.fail/heydrun](https://dev.terrible.fail/heydrun), written by `python tools/site/build.py --home`. The guides are built from `docs` and these developer docs by `python tools/site/build.py`, in two copies: the stable release's at [dev.terrible.fail/heydrun/docs](https://dev.terrible.fail/heydrun/docs/), built from `main`, and the dev builds' at [dev.terrible.fail/heydrun/docs/dev](https://dev.terrible.fail/heydrun/docs/dev/), built from `dev`. Each has these developer docs under Developers. The script catalogue at [dev.terrible.fail/heydrun/scripts](https://dev.terrible.fail/heydrun/scripts/) is built from [heydrun-scripts](https://github.com/CatsAreCool710/heydrun-scripts). `sh tools/site/deploy.sh` builds it all from GitHub and publishes it; see [releasing](releasing.md#the-website).
