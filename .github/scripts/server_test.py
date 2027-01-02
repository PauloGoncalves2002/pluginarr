"""Starts a real Paper server with an old ViaVersion, updates it through MCP, restarts, and checks the result.

Usage: server_test.py <minecraft version> <plugin jar>
"""
import json
import os
import pathlib
import shutil
import socket
import struct
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request
import zipfile

AGENT = {"User-Agent": "PauloGoncalves2002/pluginarr-ci (https://github.com/PauloGoncalves2002/pluginarr)"}
RCON_PORT = 25575
RCON_PASSWORD = "ci-only"
WEB = "http://127.0.0.1:25590"


def get(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers=AGENT), timeout=120).read()


def rcon(command):
    def packet(number, kind, text):
        body = struct.pack("<ii", number, kind) + text.encode() + b"\0\0"
        return struct.pack("<i", len(body)) + body

    def read(stream):
        size = struct.unpack("<i", stream.read(4))[0]
        data = stream.read(size)
        return struct.unpack("<i", data[:4])[0], data[8:-2].decode()

    with socket.create_connection(("127.0.0.1", RCON_PORT), 10) as connection:
        stream = connection.makefile("rb")
        connection.sendall(packet(1, 3, RCON_PASSWORD))
        assert read(stream)[0] == 1, "RCON login failed"
        connection.sendall(packet(2, 2, command))
        return read(stream)[1]


def post(path, body, **headers):
    request = urllib.request.Request(WEB + path, json.dumps(body).encode(),
                                     {"Content-Type": "application/json", **headers})
    return urllib.request.urlopen(request, timeout=180)


def wait(what, check, seconds):
    end = time.time() + seconds
    while time.time() < end:
        result = check()
        if result:
            return result
        time.sleep(1)
    raise AssertionError("Timed out: " + what)


class Server:
    def __init__(self, folder):
        self.log = folder / "output.txt"
        self.output = self.log.open("w")
        self.process = subprocess.Popen(["java", "-Xmx2G", "-jar", "paper.jar", "--nogui"], cwd=folder,
                                        stdin=subprocess.PIPE, stdout=self.output, stderr=subprocess.STDOUT)
        wait("server start", lambda: self.process.poll() is not None or "RCON running" in self.text(), 400)
        assert self.process.poll() is None, "the server stopped\n" + self.text()[-8000:]

    def text(self):
        return self.log.read_text()

    def stop(self):
        if self.process.poll() is None:
            self.process.stdin.write(b"stop\n")
            self.process.stdin.flush()
            try:
                self.process.wait(90)
            except subprocess.TimeoutExpired:
                self.process.kill()
        for line in self.text().splitlines():
            if "luginarr" in line and ("ERROR" in line or "Exception" in line):
                raise AssertionError(line)


class Mcp:
    def __init__(self, key):
        self.key = key

    def call(self, tool, **arguments):
        meta = {"io.modelcontextprotocol/protocolVersion": "2026-07-28",
                "io.modelcontextprotocol/clientCapabilities": {}}
        message = {"jsonrpc": "2.0", "id": 1, "method": "tools/call",
                   "params": {"name": tool, "arguments": arguments, "_meta": meta}}
        answer = json.load(post("/mcp", message, **{"Authorization": "Bearer " + self.key, "Mcp-Name": tool,
                                                    "MCP-Protocol-Version": "2026-07-28", "Mcp-Method": "tools/call"}))
        result = json.loads(answer["result"]["content"][0]["text"])
        print(f"> {tool} {arguments}\n{json.dumps(result)[:1500]}", flush=True)
        assert not answer["result"]["isError"], result
        return result

    def plugin(self, name):
        plugins = {plugin["name"]: plugin for plugin in self.call("list_plugins")["plugins"]}
        return plugins[name]


def main():
    minecraft, jar = sys.argv[1:]
    folder = pathlib.Path(tempfile.mkdtemp())
    plugins = folder / "plugins"
    plugins.mkdir()
    build = json.loads(get(f"https://fill.papermc.io/v3/projects/paper/versions/{minecraft}/builds"))[0]
    print("Paper", minecraft, "build", build["id"], build["channel"], flush=True)
    (folder / "paper.jar").write_bytes(get(build["downloads"]["server:default"]["url"]))
    shutil.copy(jar, plugins)

    query = urllib.parse.urlencode({"loaders": '["paper"]', "game_versions": json.dumps([minecraft])})
    versions = [version for version in json.loads(get("https://api.modrinth.com/v2/project/viaversion/version?" + query))
                if version["version_type"] == "release"]
    newest, old = versions[0]["version_number"], versions[2]
    print("ViaVersion", old["version_number"], "should become", newest, flush=True)
    file = next((file for file in old["files"] if file["primary"]), old["files"][0])
    (plugins / "ViaVersion.jar").write_bytes(get(file["url"]))

    with zipfile.ZipFile(plugins / "broken-1.0.jar", "w") as broken:
        broken.writestr("plugin.yml", "name: Broken\nversion: '1.0'\nmain: gone.Main\napi-version: '1.21'\n")

    (folder / "eula.txt").write_text("eula=true\n")
    (folder / "server.properties").write_text(
        f"online-mode=false\nenable-rcon=true\nrcon.port={RCON_PORT}\nrcon.password={RCON_PASSWORD}\n"
        "level-type=minecraft\\:flat\nview-distance=2\nsimulation-distance=2\n")

    server = Server(folder)
    try:
        password = rcon("pluginarr password").split("New password: ")[1].split()[0]
        assert password not in server.text(), "the password reached the log"
        try:
            urllib.request.urlopen(WEB + "/api/overview", timeout=10)
            raise AssertionError("the page is open to everyone")
        except urllib.error.HTTPError as refused:
            assert refused.code == 401
        login = post("/api/login", {"password": password}, **{"X-Pluginarr": "1"})
        cookie = login.headers["Set-Cookie"].split(";")[0]
        key = json.load(post("/api/key", {}, **{"X-Pluginarr": "1", "Cookie": cookie}))["key"]

        if os.environ.get("GITHUB_TOKEN"):
            saved = json.load(post("/api/github-token", {"token": os.environ["GITHUB_TOKEN"]}, **{"X-Pluginarr": "1", "Cookie": cookie}))
            assert saved["github"]["has_token"] and saved["github"]["own_token"], saved["github"]
        try:
            post("/api/github-token", {"token": "github_pat_" + "0" * 40}, **{"X-Pluginarr": "1", "Cookie": cookie})
            raise AssertionError("a wrong token was accepted")
        except urllib.error.HTTPError as refused:
            assert refused.code == 400, refused.code

        mcp = Mcp(key)
        mcp.call("check_updates")
        found = mcp.plugin("ViaVersion")
        assert found["found_by"] == "file" and found["open_source"] == "open", found
        assert found["update"]["version"] == newest, found
        assert found["supports_server"] == "ready", found
        changes = mcp.call("plugin_changes", name="ViaVersion")
        assert changes["about"] == "update" and changes["versions"][0]["version"] == newest, changes
        assert changes["versions"][0]["notes"], changes
        errors = mcp.call("list_errors", name="Broken")
        assert errors["log_readable"] and errors["not_running"][0]["state"] == "not_loaded", errors
        assert "gone.Main" in json.dumps(errors["errors"]), errors
        assert found["state"] == "running" and found["error_count"] == 0, found
        newer = mcp.call("server_upgrade")
        assert newer["minecraft"] == minecraft and newer["build"] == build["id"] and not newer["error"], newer
        alpha = mcp.call("set_channel", name="ViaVersion", channel="alpha")
        print("Newest of each channel:", alpha["newest"], flush=True)
        assert alpha["channel"] == "alpha" and alpha["own_channel"] and alpha["newest"]["stable"], alpha
        mcp.call("set_channel", channel="beta", every_plugin=True)
        assert mcp.plugin("ViaVersion")["channel"] == "beta" and not mcp.plugin("ViaVersion")["own_channel"]
        mcp.call("set_channel", channel="stable")
        mcp.call("set_channel", channel="alpha", server=True)
        assert mcp.call("server_upgrade")["accepts"] == "alpha"
        mcp.call("set_channel", channel="stable", server=True)
        forks = mcp.call("list_forks", name="ViaVersion")
        print("Forks:", [(fork["source"], fork["stars"], fork["version"]) for fork in forks["forks"]], flush=True)
        assert forks["forks"] and forks["code"].endswith("/ViaVersion"), forks
        ready = [fork for fork in forks["forks"] if fork["version"] and fork["channel"] == "stable"]
        if ready:
            moved = mcp.call("follow_fork", name="ViaVersion", page=ready[0]["source"])
            assert moved["fork_of"] == "modrinth:viaversion" and moved["update"]["version"] == ready[0]["version"], moved
            back = mcp.call("follow_fork", name="ViaVersion")
            assert back["fork_of"] is None and back["update"]["version"] == newest, back

        assert mcp.call("update_plugins", names=["ViaVersion"])["results"][0]["downloaded"]
        assert mcp.plugin("ViaVersion")["waiting"] == newest

        results = mcp.call("search_plugins", text="viabackwards")
        assert results["pages"] >= 1, results
        assert "modrinth:viabackwards" in [plugin["source"] for plugin in results["plugins"]], results
        about = mcp.call("plugin_page", source="modrinth:viabackwards")
        assert about["body"] and about["icon"] and about["release"], about
        refused = mcp.call("install_plugin", source="modrinth:viarewind")
        assert not refused["installed"] and refused["missing"] == ["ViaBackwards"], refused
        assert mcp.call("install_plugin", source="modrinth:viabackwards")["installed"]
        given = folder / "given.jar"
        with zipfile.ZipFile(given, "w") as jar_file:
            jar_file.writestr("plugin.yml", "name: Given\nversion: '1.0'\nmain: gone.Main\napi-version: '1.21'\n")
        sent = urllib.request.Request(WEB + "/api/upload", given.read_bytes(), {"X-Pluginarr": "1", "Cookie": cookie})
        assert json.load(urllib.request.urlopen(sent, timeout=60))["result"]["taken"]
        assert mcp.plugin("Given")["state"] == "new" and (plugins / "Given-1.0.jar").exists()
        mcp.call("cancel_update", name="Given")
        assert not (plugins / "Given-1.0.jar").exists()
        fresh = mcp.plugin("ViaBackwards")
        assert fresh["state"] == "new" and fresh["waiting"] == about["release"]["version"], fresh
    except BaseException:
        print(server.text()[-15000:])
        raise
    finally:
        server.stop()

    server = Server(folder)
    try:
        mcp.call("check_updates")
        found = mcp.plugin("ViaVersion")
        assert found["version"] == newest and not found["update"] and not found["waiting"], found
        assert found["earlier_versions"], found
        fresh = mcp.plugin("ViaBackwards")
        assert fresh["state"] == "running" and not fresh["waiting"] and fresh["confirmed"], fresh
        mcp.call("rollback_plugin", name="ViaVersion")
        assert mcp.plugin("ViaVersion")["waiting"] == old["version_number"]
        assert "ViaVersion" in rcon("pluginarr list")
        assert not mcp.call("list_plugins")["can_restart"]
        post("/api/allow-restart", {"allowed": True}, **{"X-Pluginarr": "1", "Cookie": cookie})
        mcp.call("restart_server")
        assert mcp.call("list_plugins")["restarting"]
        assert server.process.wait(120) == 0, "the server did not stop cleanly"
        print("All server checks passed")
    except BaseException:
        print(server.text()[-15000:])
        raise
    finally:
        server.stop()


if __name__ == "__main__":
    main()
