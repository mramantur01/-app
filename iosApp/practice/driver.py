"""driver.py <project> <database> <report.json>: the practice driver. Takes the first order of the practice database,
writes to the passenger, arrives, drives and finishes. Later orders are left alone, so the passenger can cancel one."""
import time
from base import everything, follow, now, report, say, write

DRIVER = "practice-driver"

served, since, answered = None, time.time(), False
while True:
    try:
        rides = everything("/rides")
        follow(rides)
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
        report(rides=rides, chat=chat, people=everything("/users"))
    except Exception as problem:
        print(now().strftime("%H:%M:%S"), type(problem).__name__, problem, flush=True)
        time.sleep(3)
    time.sleep(1)
