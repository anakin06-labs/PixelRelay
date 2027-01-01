# Contributing

Thank you for helping. PixelRelay handles people's saves, so a small and well-tested change is worth
more here than a large one.

## Report a problem

Open [an issue](https://github.com/anakin06-labs/PixelRelay/issues/new/choose) and choose the form that
fits. A report can be acted on when it has:

- what you did, what you expected, and what happened
- the emulator and its version, and the version of PixelRelay
- the shared log: in the app **Settings**, **Help**, then **Share** beside **Logs**. The server's
  address and your sign-in are taken out of it. It names your games, and an issue is public

**A save was lost or replaced?** Say so in the title. These reports come first. Do not press anything
more in the app before you have shared the log, and look at the game's page: earlier saves are listed there.

A security problem is reported [in private](SECURITY.md), and not as an issue.

## Ask for an emulator or a feature

Say what you want to do, and when you run into it: "I play X on two handhelds and ..." is a better start
than a setting. An emulator can be added when its saves can be told apart by game and put back safely.

New versions of the emulators that are synced are noticed by themselves: each opens an issue with the label
`emulator`, with a list of what to test. If you have that version, say in the issue what you tried and what
happened. How it goes on from there is in [RELEASING.md](docs/RELEASING.md).

## Change the code

Pull requests are welcome, for a correction, a new emulator or a feature.

1. **Fork the repository** and make a branch from `main`.
2. **Build and test it.** [BUILDING.md](docs/BUILDING.md) has the steps for the app and for PixelRelay Helper.
3. **Open a pull request** that does one thing, and say what it changes for a player.

What helps a change get in quickly:

- **For anything larger than a correction, open an issue first.** It may be planned already, or
  decided differently for a reason, and it saves you work.
- **A test that fails before the change and passes after it.** The cases are in the
  [test register](docs/TEST-PLAN.md).
- **The requirement, where behavior changes.** What the app has to do is in
  [REQUIREMENTS.md](docs/REQUIREMENTS.md), and why it does it that way in [DESIGN.md](docs/DESIGN.md).
- **Green checks on GitHub.** A change that touches saves is also tried on real handhelds before
  it is merged.

What is not merged: a change that can delete or replace a save without the player's word, one that needs a
changed RomM, analytics, ads, or links to games.

By contributing you agree that your work is released under the project's
[license](LICENSE), the GNU General Public License, version 3.

## How decisions are made

One person maintains PixelRelay and decides what goes in, in this order: no save is lost, nothing untrue
is said, it works by itself, it works the same for every supported emulator, and the page stays
simple. How versions are planned and published is in [RELEASING.md](docs/RELEASING.md).

## Conduct

Be kind and stay on the subject. Comments that insult or harass are removed, and so are links to games.
