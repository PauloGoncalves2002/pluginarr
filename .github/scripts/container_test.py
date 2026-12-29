"""Chooses server versions through Pluginarr in the real itzg/minecraft-server image, and lets Docker restart it.

Usage: container_test.py <plugin jar>
"""
import json
import os
import pathlib
import shutil
import subprocess
import sys
import tempfile

from server_test import Mcp, get, post, wait

NAME = "pluginarr-test"


def docker(*arguments):
    return subprocess.run(["docker", *arguments], check=True, capture_output=True, text=True).stdout


def builds(minecraft):
    found = json.loads(get(f"https://fill.papermc.io/v3/projects/paper/versions/{minecraft}/builds"))
    return sorted((build["id"] for build in found), reverse=True)


def main():
    data = pathlib.Path(tempfile.mkdtemp())
    (data / "plugins").mkdir()
    shutil.copy(sys.argv[1], data / "plugins")
    (data / "pluginarr-server.env").touch()
    older = builds("26.3")[1]
    docker("run", "-d", "--name", NAME, "--restart", "unless-stopped", "-p", "25590:25590", "-v", f"{data}:/data",
           "-e", f"UID={os.getuid()}", "-e", f"GID={os.getgid()}", "-e", "EULA=TRUE", "-e", "TYPE=PAPER",
           "-e", "VERSION=26.3", "-e", "MEMORY=2G", "-e", "LEVEL_TYPE=flat", "-e", "VIEW_DISTANCE=2",
           "-e", "LOAD_ENV_FROM_FILE=/data/pluginarr-server.env", "itzg/minecraft-server:java25")
    try:
        password = wait("server start", new_password, 400)
        login = post("/api/login", {"password": password}, **{"X-Pluginarr": "1"})
        cookie = login.headers["Set-Cookie"].split(";")[0]
        headers = {"X-Pluginarr": "1", "Cookie": cookie}
        mcp = Mcp(json.load(post("/api/key", {}, **headers))["key"])
        post("/api/allow-restart", {"allowed": True}, **headers)

        mcp.call("check_updates")
        first = mcp.call("server_upgrade")
        assert first["minecraft"] == "26.3" and first["image_version"] == "26.3" and first["build"] != older, first
        assert mcp.call("paper_builds", minecraft="26.3")["builds"][1]["build"] == older

        mcp.call("set_server_version", minecraft="26.3", build=older)
        restart(mcp)
        assert mcp.call("server_upgrade")["build"] == older

        mcp.call("set_server_version", minecraft="26.4.1")
        restart(mcp)
        moved = mcp.call("server_upgrade")
        assert moved["minecraft"] == "26.4.1" and moved["next"]["minecraft"] == "26.4.1", moved
        assert not moved["next"]["changes"], moved
        print("All container checks passed")
    except BaseException:
        print(docker("logs", "--tail", "150", NAME))
        raise
    finally:
        docker("rm", "-f", NAME)


def new_password():
    try:
        return docker("exec", NAME, "rcon-cli", "pluginarr password").split("New password: ")[1].split()[0]
    except (subprocess.CalledProcessError, IndexError):
        return None


def restart(mcp):
    before = mcp.call("list_plugins", filter="waiting")["started"]
    mcp.call("restart_server")

    def back():
        try:
            return mcp.call("list_plugins", filter="waiting")["started"] != before
        except OSError:
            return False
    wait("restart", back, 400)


if __name__ == "__main__":
    main()
