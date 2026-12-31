"""driver.py <project> <database> <report.json>: the practice driver. Takes the first order of the practice database,
writes to the passenger, arrives, drives and finishes. Later orders are left alone, so the passenger can cancel one."""
import time
from base import everything, follow, now, report, say, write

DRIVER = "practice-driver"

served, since, answered = None, time.time(), False
began = {}  # when each state of the ride came
told = 0  # when the car last told where it is


def where(ride):
    """The car comes from 500 m away in 20 seconds and drives to the destination in 25."""
    a = (ride["pickupLat"], ride["pickupLng"])
    b = (ride["dropoffLat"], ride["dropoffLng"])
    if ride["status"] == "ASSIGNED": a, b = (a[0] + 0.0045, a[1]), a
    share = min((time.time() - began.setdefault(ride["status"], time.time())) / (20 if ride["status"] == "ASSIGNED" else 25), 1)
    return dict(driverLat=a[0] + (b[0] - a[0]) * share, driverLng=a[1] + (b[1] - a[1]) * share)


while True:
    try:
        rides = everything("/rides")
        follow(rides)
        waiting = [r for r in rides if r["status"] == "SEARCHING"]
        if served is None and waiting:
            served, since = min(waiting, key=lambda r: r["createdAt"])["id"], time.time()
        mine = next((r for r in rides if r["id"] == served), None)
        chat = everything(f"/rides/{served}/messages") if served else []
        passed = time.time() - since
        step = None
        if mine is None:
            pass
        elif mine["status"] == "SEARCHING" and passed > 20:
            step = dict(status="ASSIGNED", driverId=DRIVER, driverName="Учебный водитель", driverCar="Toyota Camry", driverPlate="01KG777AAA",
                        driverPayPhone="", driverRatingAvg=4.9, driverTrips=120, driverDeaf=False, acceptedAt=now())
        elif mine["status"] == "ASSIGNED":
            if any(m.get("role") == "passenger" for m in chat) and not answered:
                say(served, "Хорошо, жду вас", DRIVER, "driver"); answered, since = True, time.time()
            elif passed > (20 if answered else 240):
                step = dict(status="ARRIVED", arrivedAt=now())
        elif mine["status"] == "ARRIVED" and passed > 25:
            step = dict(status="IN_PROGRESS", startedAt=now())
        elif mine["status"] == "IN_PROGRESS" and passed > 25:
            step = dict(status="COMPLETED", completedAt=now())
        if step:
            write(f"/rides/{served}", updatedAt=now(), **step); since = time.time()
            if step["status"] == "ASSIGNED": say(served, "Здравствуйте, еду к вам", DRIVER, "driver")
        elif mine and mine["status"] in ("ASSIGNED", "IN_PROGRESS") and time.time() - told >= 4:
            told = time.time(); write(f"/rides/{served}", **where(mine))
        report(rides=rides, chat=chat, people=everything("/users"))
    except Exception as problem:
        print(now().strftime("%H:%M:%S"), type(problem).__name__, problem, flush=True)
        time.sleep(3)
    time.sleep(1)
