import XCTest

/// A whole ride on the practice server (iosApp/practice): registration, order, chat, arrival, receipt, and a cancelled order.
/// Nothing here reaches the real database or a real driver.
final class PracticeOrder: Pages {
    override func setUp() {
        app.launchEnvironment["PRACTICE_SERVER"] = "127.0.0.1"
        open()
    }

    private func see(_ text: String, within seconds: TimeInterval, _ problem: String) {
        XCTAssertTrue(find(text).waitForExistence(timeout: seconds), problem)
    }

    private func write(_ text: String, into field: String) {
        tap(field, pause: 1); app.typeText(text); Thread.sleep(forTimeInterval: 1)
    }

    /// From the main page to the price page with both places chosen. The map is moved first, so that the ride goes to another place.
    private func choosePlaces() {
        openSearch(); tap("pick_dropoff_on_map", pause: 6)
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.6))
            .press(forDuration: 0.1, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.2, dy: 0.3)))
        Thread.sleep(forTimeInterval: 6); shot("order_place")
        tap("map_point_done", pause: 8); pickedUpHere()
    }

    func test1Ride() {
        choosePlaces(); tap("primary_order_ride_button")
        shot("order_sign_in"); words("order_sign_in")
        write("0555123456", into: "guest_phone_input"); tap("sign_in_guest", pause: 2)
        write("Тест", into: "register_name"); shot("order_name")
        tap("register_submit", pause: 1); respectNote("order_respect"); shot("order_searching"); words("order_searching")

        see("Учебный водитель", within: 60, "the app did not show the driver who took the order")
        // The car tells where it is every few seconds: the picture must show it on the map.
        Thread.sleep(forTimeInterval: 8); shot("order_driver"); words("order_driver")
        XCTAssertFalse(find("уточняем время").exists, "the car is on its way, but the app does not know where it is")
        tap("open_driver_chat_button")
        see("Здравствуйте, еду к вам", within: 15, "the driver's message did not come")
        write("Я у входа", into: "driver_chat_input"); tap("driver_chat_send_button", pause: 1)
        see("Хорошо, жду вас", within: 30, "the driver's answer did not come")
        shot("order_chat"); words("order_chat")
        tap("close_driver_chat_button")

        see("Водитель прибыл", within: 60, "the app did not say that the driver has arrived"); shot("order_arrived")
        Thread.sleep(forTimeInterval: 38); shot("order_going"); words("order_going")
        see("Готово", within: 60, "no receipt at the end of the ride"); Thread.sleep(forTimeInterval: 2); shot("order_receipt"); words("order_receipt")
        tap("Готово"); shot("order_after")
        // The offer to add Google or an e-mail comes only when the receipt is closed.
        XCTAssertTrue(find("guest_offer_account").waitForExistence(timeout: 8), "no offer to keep the trips after the first ride")
        tap("Не сейчас")
    }

    /// The person stays signed in after the app is closed, sees the ride among the trips and cancels a new order.
    func test2Cancel() {
        tap("Мои поездки"); shot("order_trips"); words("order_trips")
        app.terminate(); app.launch(); Thread.sleep(forTimeInterval: 6)
        choosePlaces(); tap("primary_order_ride_button", pause: 1)
        XCTAssertFalse(find("guest_phone_input").exists, "the app forgot who is signed in")
        respectNote("order_respect_again")
        shot("order_second")
        tap("cancel_ride_button", pause: 2); shot("order_cancel"); words("order_cancel")
        tap("cancel_reason_2", pause: 1)
        Thread.sleep(forTimeInterval: 5); shot("order_cancelled")
    }

    /// The server falls silent. The app says that the order is not sent, and an order cancelled meanwhile is cancelled on the server too:
    /// before, it was sent by itself later and a driver came for nothing.
    func test3NoInternet() {
        choosePlaces()
        let before = rides().count, silence = folder.appendingPathComponent("no-net")
        FileManager.default.createFile(atPath: silence.path, contents: nil)
        defer { try? FileManager.default.removeItem(at: silence) }
        Thread.sleep(forTimeInterval: 3)
        tap("primary_order_ride_button", pause: 1); respectNote("order_respect_no_net")
        see("заказ ещё не отправлен", within: 25, "the app did not say that the order was not sent"); shot("order_no_net")
        tap("cancel_ride_button", pause: 2); tap("cancel_reason_2", pause: 2)

        try? FileManager.default.removeItem(at: silence)
        let end = Date().addingTimeInterval(90)
        while Date() < end, rides().count == before || rides().last?["status"] as? String != "CANCELLED" { Thread.sleep(forTimeInterval: 3) }
        XCTAssertEqual(rides().count, before + 1, "the server did not hear of the order")
        XCTAssertEqual(rides().last?["status"] as? String, "CANCELLED", "a cancelled order came to life")
        XCTAssertFalse(find("cancel_ride_button").exists, "the cancelled order is on the screen again"); shot("order_no_net_after")
    }

    /// The orders on the practice server, the newest last (the practice driver writes them down every second or two).
    private func rides() -> [[String: Any]] {
        guard let data = try? Data(contentsOf: folder.appendingPathComponent("practice.json")),
              let all = try? JSONSerialization.jsonObject(with: data) as? [String: Any], let rides = all["rides"] as? [[String: Any]] else { return [] }
        return rides.sorted { ($0["createdAt"] as? String ?? "") < ($1["createdAt"] as? String ?? "") }
    }
}
