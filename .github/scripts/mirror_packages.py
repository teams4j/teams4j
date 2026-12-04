"""Copies one released version from Maven Central to GitHub Packages, file for file."""

import base64
import hashlib
import os
import re
import sys
import time
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET

VERSION = os.environ["VERSION"]
CENTRAL = "https://repo1.maven.org/maven2/io/github/teams4j"
PACKAGES = "https://maven.pkg.github.com/teams4j/teams4j/io/github/teams4j"
AUTH = "Basic " + base64.b64encode(f"{os.environ['GITHUB_ACTOR']}:{os.environ['GITHUB_TOKEN']}".encode()).decode()


def fetch(url, auth=False):
    """The body, or None on 404."""
    request = urllib.request.Request(url, headers={"Authorization": AUTH} if auth else {})
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            return response.read()
    except urllib.error.HTTPError as e:
        if e.code == 404:
            return None
        raise


def put(url, body):
    request = urllib.request.Request(url, data=body, method="PUT", headers={"Authorization": AUTH})
    with urllib.request.urlopen(request, timeout=120):
        pass


def wait_for(url, minutes):
    for _ in range(minutes):
        body = fetch(url)
        if body is not None:
            return body
        time.sleep(60)
    sys.exit(f"Central does not serve {url} after {minutes} minutes")


def with_version(metadata, artifact):
    """maven-metadata.xml with VERSION listed, as a Maven deploy would leave it."""
    if metadata is None:
        root = ET.fromstring(
            f"<metadata><groupId>io.github.teams4j</groupId><artifactId>{artifact}</artifactId>"
            "<versioning><versions/></versioning></metadata>"
        )
    else:
        root = ET.fromstring(metadata)
    versioning = root.find("versioning")
    versions = versioning.find("versions")
    listed = [v.text for v in versions.findall("version")]
    if VERSION not in listed:
        ET.SubElement(versions, "version").text = VERSION
        listed.append(VERSION)
    newest = max(listed, key=lambda v: [int(part) for part in v.split(".")])
    for tag in ("latest", "release"):
        element = versioning.find(tag)
        if element is None:
            element = ET.SubElement(versioning, tag)
        element.text = newest
    updated = versioning.find("lastUpdated")
    if updated is None:
        updated = ET.SubElement(versioning, "lastUpdated")
    updated.text = time.strftime("%Y%m%d%H%M%S", time.gmtime())
    return b'<?xml version="1.0" encoding="UTF-8"?>\n' + ET.tostring(root)


def main():
    if not re.fullmatch(r"\d+\.\d+\.\d+", VERSION):
        sys.exit(f"not X.Y.Z: {VERSION}")
    # The BOM names every module, so it is the list of what the version consists of.
    bom = wait_for(f"{CENTRAL}/teams4j-bom/{VERSION}/teams4j-bom-{VERSION}.pom", 90).decode()
    artifacts = ["teams4j-bom"] + sorted(set(re.findall(r"<artifactId>(teams4j-[a-z0-9-]+)</artifactId>", bom)) - {"teams4j-bom"})
    for artifact in artifacts:
        wait_for(f"{CENTRAL}/{artifact}/{VERSION}/{artifact}-{VERSION}.pom", 30)
    for artifact in artifacts:
        if fetch(f"{PACKAGES}/{artifact}/{VERSION}/{artifact}-{VERSION}.pom", auth=True) is not None:
            print(f"{artifact}: already there")
            continue
        listing = fetch(f"{CENTRAL}/{artifact}/{VERSION}/").decode()
        files = sorted(set(re.findall(rf'href="({re.escape(artifact)}-{re.escape(VERSION)}[^"/]*)"', listing)))
        # The POM last: it is what makes the version appear.
        files.sort(key=lambda name: name.endswith(".pom"))
        for name in files:
            put(f"{PACKAGES}/{artifact}/{VERSION}/{name}", fetch(f"{CENTRAL}/{artifact}/{VERSION}/{name}"))
        metadata = with_version(fetch(f"{PACKAGES}/{artifact}/maven-metadata.xml", auth=True), artifact)
        put(f"{PACKAGES}/{artifact}/maven-metadata.xml", metadata)
        for algorithm in ("md5", "sha1"):
            digest = hashlib.new(algorithm, metadata).hexdigest().encode()
            put(f"{PACKAGES}/{artifact}/maven-metadata.xml.{algorithm}", digest)
        print(f"{artifact}: {len(files)} files")


main()
