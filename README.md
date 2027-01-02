# Pluginarr

Keeps the plugins of a Paper server up to date. It has a web page in English and Portuguese, and an MCP server, so that Claude and other AI clients can do the same things.

- **Updates.** Finds each plugin on Modrinth, Hangar, GitHub or SpigotMC, by the file itself where possible. Install one, install all, or let Pluginarr install them for you.
- **Discover.** Search Modrinth and Hangar from the page, with descriptions and pictures, and install plugins for the next restart.
- **Your own plugins.** Drag jar files onto the page, or follow a GitHub repository, also a private one.
- **Table.** Search, filter and sort your plugins, and choose which columns show and in what order.
- **Stable, beta or alpha.** Choose which versions to take, for all plugins, for one, or for Paper itself. Betas show in orange and alphas in red.
- **Forks.** Take a plugin's updates from a fork.
- **Server version.** Tells whether you can move to a newer Minecraft version, and which plugins hold you back.
- **Open source.** Shows which plugins are open source, with the licence and a link to the code.
- **Errors.** Shows which plugins did not load or stopped, and the errors each one wrote to the server log since the start.
- **Release notes.** Shows what changed in each version between yours and the new one.
- **Undo.** Keeps the earlier versions of each plugin and puts one back when an update goes wrong.

Needs Paper 1.21.4 or later and Java 21 or later. Tested on Paper 1.21.4 and 26.3.

## Install

1. Put the jar from [Releases](https://github.com/PauloGoncalves2002/pluginarr/releases) in `plugins` and restart the server.
2. Run `pluginarr password` in the server console. It shows a new password.
3. Open `http://your-server:25590` and sign in. You can choose your own password under Settings.

Docker needs port 25590 published as well.

After five wrong passwords in 15 minutes, an address has to wait. Anyone who can sign in can change the software on your server. Put the page behind HTTPS, through a reverse proxy or a tunnel, before you open it to the internet. If `https://…/mcp` does not show as the address in Settings, set `web.public-url` in `config.yml`.

## How updates work

A new version is downloaded to the server's `update` folder, and the server swaps it in at the next restart. Running plugins are never touched. Before that, Pluginarr checks that:

- the file matches the checksum the site published, where there is one;
- it holds the same plugin, and not another one;
- it runs on your Minecraft and Java versions, and the plugins it needs are installed.

Each plugin follows the general rule or its own: **install automatically**, **only tell me** (the default) or **ignore**. Automatic updates are stricter than the button. They need a certain page, a published checksum, a stable version (or a beta or alpha, where you chose them), and authors who declare your Minecraft version.

Under Settings you choose which versions all plugins take, and under a plugin's details what that one takes. With the automatic rule, those versions then install by themselves too.

- **Stable** takes finished versions only.
- **Beta** also takes betas and release candidates. A GitHub or Hangar version that is only marked as unfinished counts as beta.
- **Alpha** takes everything, with snapshots and development builds.

Paper has its own choice, beside the server version. It decides which builds count as good enough to move to. The newest stable version, chosen with "Always the newest stable", stays on stable builds.

You can also follow a fork under a plugin's details. Pluginarr lists the best-known forks on GitHub of the plugin's code, or you give the fork's page. The fork's newest version then shows as an update, even when its number is lower, and later updates come from the fork. A fork has to use the same plugin name, and GitHub does not say which Minecraft versions a release is for, so those updates are never automatic. You can go back to the original at any time.

If a plugin is found only by its name, Pluginarr asks you to confirm the page and installs nothing from it until you do. Different plugins often share a name.

GitHub allows 60 requests an hour from one address. Pluginarr keeps its answers and shows the last ones when GitHub refuses. If you take many plugins from GitHub, or check often, add a token under Settings: a [fine-grained token](https://github.com/settings/personal-access-tokens/new) with no permissions. It is kept in `plugins/Pluginarr/settings.json` and sent only to GitHub.

To follow a **private repository**, the token has to cover it: choose "Only select repositories", pick the repository, and give **Contents** read-only access. Then give the repository's page under Discover, or under the details of a plugin you already have. Its releases need the jar as an attached file. With the automatic rule these versions install by themselves, although GitHub does not say which Minecraft versions they are for, as long as the file fits your Minecraft and Java versions. Whoever can sign in to Pluginarr can read the release notes of that repository.

When a release on GitHub holds several plugins, Pluginarr takes the file that is named like the installed one.

SpigotMC publishes no checksums, so for plugins found there Pluginarr gives you the link instead of installing.

"No support declared" means just that: the authors have not listed the version. Many such plugins still work, so try them on a copy of the server.

## New plugins

A new plugin goes into the `plugins` folder and starts at the next restart. Until then you can cancel it. Pluginarr installs only versions that declare your Minecraft version and have a published checksum, and it tells you when another plugin is needed first. SpigotMC is not searched, because plugins there cannot be checked or installed from here.

Under Discover you can also give the page of a GitHub repository. Pluginarr takes its newest release and then only checks what the file says about itself.

To install a file, drag it onto the page or choose it under Discover. It can be up to 100 MB. If you already have the plugin, its file is replaced at the next restart and the old version is kept. Putting in an older version turns automatic updates off for that plugin. Nothing but the file itself is checked, so use only files you trust.

Pictures load straight from Modrinth, Hangar, GitHub or Imgur, so those sites see the address of whoever opens the page.

## Restarting

Pluginarr can only stop the server. Something else has to start it again, such as a Docker container with the restart rule `unless-stopped`. When yours does, turn the restart button on in the page, or set `restart.enabled` in `config.yml`.

## Errors

Errors come from `logs/latest.log`, so they include what happened before Pluginarr was loaded. Warnings count only when they come with a stack trace. An error that the log does not tie to a plugin is listed under other server errors.

## MCP

Add `https://your-address/mcp` as a connector in Claude and sign in with the page's password. For clients that cannot sign in, create a key under Settings and send it as `Authorization: Bearer <key>`.

| Tool | What it does |
| --- | --- |
| `list_plugins` | Lists plugins, updates, licences and pages |
| `check_updates` | Asks all the sites again |
| `update_plugins` | Downloads updates for the next restart |
| `plugin_changes` | Shows the notes of each version up to the update |
| `list_errors` | Lists stopped plugins and the errors in the log |
| `search_plugins` | Searches Modrinth and Hangar for new plugins |
| `plugin_page` | Shows the full description of one |
| `install_plugin` | Installs one, for the next restart |
| `cancel_update` | Drops a downloaded update or a new plugin |
| `rollback_plugin` | Puts an earlier version back |
| `set_update_rule` | Sets auto, notify or ignore |
| `set_plugin_page` | Says where a plugin comes from |
| `set_channel` | Chooses stable, beta or alpha for one plugin, all of them or Paper |
| `list_forks` | Lists the best-known forks of a plugin |
| `follow_fork` | Takes updates from a fork, or from the original again |
| `server_upgrade` | Checks each plugin against newer Minecraft versions |
| `paper_builds` | Lists the Paper builds of a Minecraft version |
| `set_server_version` | Chooses what the next restart installs, on the `itzg/minecraft-server` image |
| `restart_server` | Restarts the server, if that is turned on |

## Commands

All need the `pluginarr.admin` permission, which operators have.

| Command | What it does |
| --- | --- |
| `/pluginarr list` | Shows the updates |
| `/pluginarr check` | Looks for updates now |
| `/pluginarr update <plugin\|all>` | Downloads updates for the next restart |
| `/pluginarr cancel <plugin>` | Drops a downloaded update |
| `/pluginarr rollback <plugin> [version]` | Puts an earlier version back |
| `/pluginarr upgrade` | Checks newer Minecraft versions |
| `/pluginarr password` | Makes a new password and signs everyone out |

## Docker image `itzg/minecraft-server`

That image downloads the server version named by `VERSION` each time it starts. With `VERSION=LATEST`, any restart can move you to a new Minecraft version. Pluginarr warns you about it.

You can choose the Minecraft version and the Paper build on the page. Set this up once:

1. Create the file `pluginarr-server.env` in the server's data folder. It can be empty. Give it the same owner as the folder.
2. Add the variable `LOAD_ENV_FROM_FILE=/data/pluginarr-server.env` to the container, and start it again.

Pluginarr writes your choice to that file, and the image reads it at each start, before `VERSION`. Keep the file for as long as the variable is there: the image does not start without it. If you ever choose a version that does not start, change `VERSION` in the file, or empty it to go back to the container's own settings.

You can go to a newer Minecraft, but not back, because the worlds are converted for good. Make a backup first. Older builds of the same Minecraft version are fine.

## Build

`mvn package` makes `target/Pluginarr-<version>.jar`.

## Licence

MIT
