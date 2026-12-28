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

    /// From the main page to the price page with both places chosen.
    private func choosePlaces() {
        tap("home_search"); tap("pick_dropoff_on_map", pause: 6)
        tap("map_point_done", pause: 8); pickedUpHere()
    }

    func test1Ride() {
        choosePlaces(); tap("primary_order_ride_button")
        shot("order_sign_in"); words("order_sign_in")
        write("0555123456", into: "guest_phone_input"); tap("sign_in_guest", pause: 2)
        write("Тест", into: "register_name"); shot("order_name")
        tap("register_submit", pause: 1); respectNote("order_respect"); shot("order_searching"); words("order_searching")

        see("Учебный водитель", within: 60, "the app did not show the driver who took the order")
        Thread.sleep(forTimeInterval: 2); shot("order_driver"); words("order_driver")
        tap("open_driver_chat_button")
        see("Здравствуйте, еду к вам", within: 15, "the driver's message did not come")
        write("Я у входа", into: "driver_chat_input"); tap("driver_chat_send_button", pause: 1)
        see("Хорошо, жду вас", within: 30, "the driver's answer did not come")
        shot("order_chat"); words("order_chat")
        tap("close_driver_chat_button")

        see("Водитель прибыл", within: 60, "the app did not say that the driver has arrived"); shot("order_arrived")
        Thread.sleep(forTimeInterval: 32); shot("order_going"); words("order_going")
        see("Готово", within: 60, "no receipt at the end of the ride"); shot("order_receipt"); words("order_receipt")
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
}
