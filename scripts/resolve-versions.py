#!/usr/bin/env python3
"""Resolve Fabric dependency versions for MC 1.21.11 from official metadata and write mod/gradle.properties.
No version string is hardcoded here, everything comes from meta.fabricmc.net / maven.fabricmc.net at run time."""
import json, urllib.request, xml.etree.ElementTree as ET, pathlib, sys
MC = "1.21.11"
def get(u):
    with urllib.request.urlopen(u, timeout=30) as r: return r.read()
loaders = json.loads(get(f"https://meta.fabricmc.net/v2/versions/loader/{MC}"))
loader = next(x["loader"]["version"] for x in loaders if x["loader"].get("stable"))
yarn = json.loads(get(f"https://meta.fabricmc.net/v2/versions/yarn/{MC}"))[0]["version"]
meta = ET.fromstring(get("https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml"))
api = [v.text for v in meta.iter("version") if v.text.endswith("+" + MC)][-1]
out = f"""org.gradle.jvmargs=-Xmx2G
org.gradle.parallel=true
minecraft_version={MC}
yarn_mappings={yarn}
loader_version={loader}
fabric_version={api}
"""
p = pathlib.Path(__file__).resolve().parent.parent / "mod" / "gradle.properties"
p.write_text(out); print(out)
