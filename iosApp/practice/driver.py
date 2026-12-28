"""driver.py <project> <database> <report.json>: the practice driver. Takes the first order of the practice database,
writes to the passenger, arrives, drives and finishes. Later orders are left alone, so the passenger can cancel one.
It writes with the emulator's own master key ("owner"); the passenger's app has to pass the real rules."""
import json, sys, time, urllib.request
from datetime import datetime, timezone

PROJECT, DATABASE, REPORT = sys.argv[1:4]
BASE = f"http://127.0.0.1:8085/v1/projects/{PROJECT}/databases/{DATABASE}/documents"
DRIVER = "practice-driver"


def ask(path, data=None, method=None):
    request = urllib.request.Request(BASE + path, json.dumps(data).encode() if data is not None else None,
                                     {"Authorization": "Bearer owner", "Content-Type": "application/json"}, method=method)
    with urllib.request.urlopen(request, timeout=10) as answer:
        return json.loads(answer.read() or b"{}")


def packed(value):
    if isinstance(value, bool): return {"booleanValue": value}
    if isinstance(value, int): return {"integerValue": str(value)}
    if isinstance(value, float): return {"doubleValue": value}
    if isinstance(value, datetime): return {"timestampValue": value.strftime("%Y-%m-%dT%H:%M:%S.%fZ")}
    return {"stringValue": value}


def plain(document):
    return {key: next(iter(value.values())) for key, value in document.get("fields", {}).items()} | {"id": document["name"].split("/")[-1]}


def everything(path):
    return [plain(d) for d in ask(path + "?pageSize=100").get("documents", [])]


def write(path, **fields):
    mask = "&".join(f"updateMask.fieldPaths={key}" for key in fields)
    ask(f"{path}?{mask}", {"fields": {k: packed(v) for k, v in fields.items()}}, "PATCH")


def say(ride, text):
    ask(f"/rides/{ride}/messages", {"fields": {k: packed(v) for k, v in dict(senderId=DRIVER, role="driver", text=text, createdAt=now()).items()}}, "POST")


def now(): return datetime.now(timezone.utc)


served, since, answered, seen = None, time.time(), False, {}
while True:
    try:
        rides = everything("/rides")
        for ride in rides:
            if seen.get(ride["id"]) != ride["status"]:
                seen[ride["id"]] = ride["status"]
                print(now().strftime("%H:%M:%S"), ride["id"], ride["status"], ride["priceSom"], ride["pickupAddress"], "->", ride["dropoffAddress"], flush=True)
        if served is None and rides:
            served, since = min(rides, key=lambda r: r["createdAt"])["id"], time.time()
        mine = next((r for r in rides if r["id"] == served), None)
        chat = everything(f"/rides/{served}/messages") if served else []
        passed = time.time() - since
        step = None
        if mine is None:
            pass
        elif mine["status"] == "SEARCHING" and passed > 12:
            step = dict(status="ASSIGNED", driverId=DRIVER, driverName="Учебный водитель", driverCar="Toyota Camry", driverPlate="01KG777AAA",
                        driverPayPhone="", driverRatingAvg=4.9, driverTrips=120, driverDeaf=False, acceptedAt=now())
        elif mine["status"] == "ASSIGNED":
            if any(m.get("role") == "passenger" for m in chat) and not answered:
                say(served, "Хорошо, жду вас"); answered, since = True, time.time()
            elif passed > (20 if answered else 240):
                step = dict(status="ARRIVED", arrivedAt=now())
        elif mine["status"] == "ARRIVED" and passed > 25:
            step = dict(status="IN_PROGRESS", startedAt=now())
        elif mine["status"] == "IN_PROGRESS" and passed > 25:
            step = dict(status="COMPLETED", completedAt=now())
        if step:
            write(f"/rides/{served}", updatedAt=now(), **step); since = time.time()
            if step["status"] == "ASSIGNED": say(served, "Здравствуйте, еду к вам")
        with open(REPORT, "w", encoding="utf-8") as report:
            json.dump({"rides": rides, "chat": chat, "people": everything("/users")}, report, ensure_ascii=False, indent=1)
    except Exception as problem:
        print(now().strftime("%H:%M:%S"), type(problem).__name__, problem, flush=True)
        time.sleep(3)
    time.sleep(1)
