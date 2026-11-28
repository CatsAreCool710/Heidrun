# Heydrun for developers

These pages are for working on Heydrun itself. The guides for using it are in [docs](../docs/index.md), published at [dev.terrible.fail/heydrun](https://dev.terrible.fail/heydrun).

- [Contributing](../CONTRIBUTING.md): reporting bugs, building, and what a change needs.
- [The accessibility kit](accessibility-kit.md): the shared parts Heydrun's screens are built from, and why each works the way it does.
- [Releasing](releasing.md): the dev and stable channels, version numbers, and how to publish a release.
- [+AGE handshake](age-handshake-spec.md), [+AGE wire format](age-wire-format.md) and [+AGM wire format](agm-wire-format.md): the encryption protocols Heydrun shares with HexDroid.

The website is built from `docs` by `python tools/site/build.py`, into `build/site`.
