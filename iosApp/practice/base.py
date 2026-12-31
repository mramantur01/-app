"""What the practice driver and the practice passenger both need: the practice database, read and written with the
emulator's own master key ("owner"). The app itself has to pass the real rules."""
import json, os, sys, urllib.request
from datetime import datetime, timezone

PROJECT, DATABASE, REPORT = sys.argv[1:4]
SERVER = "http://127.0.0.1:8085"
BASE = f"{SERVER}/v1/projects/{PROJECT}/databases/{DATABASE}/documents"


def ask(path, data=None, method=None):
    request = urllib.request.Request(BASE + path, json.dumps(data).encode() if data is not None else None,
                                     {"Authorization": "Bearer owner", "Content-Type": "application/json"}, method=method)
    with urllib.request.urlopen(request, timeout=10) as answer:
        return json.loads(answer.read() or b"{}")


def packed(value):
    if isinstance(value, bool): return {"booleanValue": value}
    if isinstance(value, int): return {"integerValue": str(value)}
    if isinstance(value, float): return {"doubleValue": value}
    if value is None: return {"nullValue": None}
    if isinstance(value, list): return {"arrayValue": {"values": [packed(v) for v in value]}}
    if isinstance(value, datetime): return {"timestampValue": value.strftime("%Y-%m-%dT%H:%M:%S.%fZ")}
    return {"stringValue": value}


def plain(document):
    return {key: next(iter(value.values())) for key, value in document.get("fields", {}).items()} | {"id": document["name"].split("/")[-1]}


def everything(path):
    return [plain(d) for d in ask(path + "?pageSize=100").get("documents", [])]


def write(path, **fields):
    mask = "&".join(f"updateMask.fieldPaths={key}" for key in fields)
    ask(f"{path}?{mask}", {"fields": {k: packed(v) for k, v in fields.items()}}, "PATCH")


def say(ride, text, who, role):
    ask(f"/rides/{ride}/messages", {"fields": {k: packed(v) for k, v in dict(senderId=who, role=role, text=text, createdAt=now()).items()}}, "POST")


def now(): return datetime.now(timezone.utc)


seen = {}


def follow(rides):
    """Writes down every new state of every order."""
    for ride in rides:
        if seen.get(ride["id"]) != ride["status"]:
            seen[ride["id"]] = ride["status"]
            print(now().strftime("%H:%M:%S"), ride["id"], ride["status"], ride["priceSom"], ride["pickupAddress"], "->", ride["dropoffAddress"], flush=True)


def report(**what):
    # Written aside and put in place at once: a test reads it at any moment.
    with open(REPORT + ".new", "w", encoding="utf-8") as file:
        json.dump(what, file, ensure_ascii=False, indent=1)
    os.replace(REPORT + ".new", REPORT)
