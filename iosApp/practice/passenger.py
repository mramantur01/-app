"""passenger.py <project> <database> <report.json> <account.txt>: the practice passenger, and the account of a driver.
Makes an account with a random password on the practice server and gives it the driver's role, as the owner does.
When that driver goes on the line, orders a ride next to them and answers in the chat. An order nobody took is
cancelled and made again, as people do: the driver has 10 seconds for it, and the Mac of GitHub is slow."""
import json, secrets, sys, time, urllib.request
from base import PROJECT, everything, follow, now, plain, ask, report, say, write

PASSENGER = "practice-passenger"
WAITS = 45  # seconds until an order nobody took is made again


def account():
    mail, word = f"driver{secrets.randbelow(10000)}@example.com", secrets.token_hex(6)
    request = urllib.request.Request(
        "http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signUp?key=practice",
        json.dumps(dict(email=mail, password=word, displayName="Азамат", returnSecureToken=True)).encode(), {"Content-Type": "application/json"})
    with urllib.request.urlopen(request, timeout=10) as answer:
        uid = json.loads(answer.read())["localId"]
    write(f"/roles/{uid}", role="driver", car="Toyota Camry 70, белый", plate="01KG777AAA", payPhone="", tariffs=["economy", "comfort"])
    # The form this driver filled in, with a fresh photo check: without it the app takes them for somebody let in by hand.
    write(f"/registrations/{uid}", userId=uid, type="driver", fullName="Азамат", phone="0555000001", passportNumber="PRACTICE", createdAt=now(), photoCheckAt=now())
    write(f"/driver_applications/{uid}", userId=uid, status="approved", fullName="Азамат", phone="0555000001", createdAt=now())
    with open(sys.argv[4], "w") as file:
        file.write(f"{mail}\n{word}\n")
    return uid


driver, ordered, wrote, thanked, times, since = account(), None, False, False, 0, 0
print("the driver's account is ready", driver, flush=True)
while True:
    try:
        rides = everything("/rides")
        follow(rides)
        online = [d for d in everything("/driver_locations") if d["id"] == driver]
        mine = next((r for r in rides if r["id"] == ordered), None)
        if mine and mine["status"] == "SEARCHING" and time.time() - since > WAITS and times < 6:
            write(f"/rides/{ordered}", status="CANCELLED", updatedAt=now())
            ordered = None
        if online and ordered is None:
            print("the driver is on the line at", online[0]["lat"], online[0]["lng"], online[0]["city"], flush=True)
            time.sleep(3 if times else 12)
            times += 1; since = time.time()
            ordered = f"practice-ride-{times}"
            write(f"/rides/{ordered}", passengerId=PASSENGER, passengerName="Айгуль", status="SEARCHING", driverId=None, serviceType="TAXI",
                  city=online[0]["city"], pickupAddress="Проспект Чуй, 147", dropoffAddress="Проспект Манаса, 40",
                  pickupLat=42.8752, pickupLng=74.5706, dropoffLat=42.8655, dropoffLng=74.5868, priceSom=180, paymentMethod="CASH",
                  passengerPhone="0555000000", passengerTrips=12, passengerRatingAvg=4.9, createdAt=now(), updatedAt=now())
        chat = everything(f"/rides/{ordered}/messages") if ordered else []
        if mine and mine["status"] == "ASSIGNED" and not wrote:
            say(ordered, "Я у входа в парк", PASSENGER, "passenger"); wrote = True
        if any(m.get("senderId") == driver for m in chat) and not thanked:
            say(ordered, "Хорошо, спасибо", PASSENGER, "passenger"); thanked = True
        report(rides=rides, chat=chat, online=online)
    except Exception as problem:
        print(now().strftime("%H:%M:%S"), type(problem).__name__, problem, flush=True)
        time.sleep(3)
    time.sleep(1)
