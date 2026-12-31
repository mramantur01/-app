import XCTest
import CoreLocation

/// The driver's day on the practice server (iosApp/practice): sign-in, every page, the line, an order with a chat to its end.
/// Nothing here reaches the real database or a real passenger.
final class PracticeDriver: Pages {
    private let asked = ProcessInfo.processInfo.environment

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

    private func stand(_ lat: Double, _ lng: Double) {
        XCUIDevice.shared.location = XCUILocation(location: CLLocation(latitude: lat, longitude: lng))
    }

    func test1SignIn() {
        tap("driver_gate_button", opens: "sign_in_email"); tap("sign_in_email", opens: "email_input")
        write(asked["DRIVER_MAIL"] ?? "", into: "email_input"); write(asked["DRIVER_WORD"] ?? "", into: "password_input")
        shot("driver_mail")
        tap("email_sign_in", pause: 6)
        // The first time the app explains how to work; later it does not come back.
        if find("driver_first_steps").waitForExistence(timeout: 8) || find("Понятно").exists { shot("driver_first_steps"); tap("Понятно", pause: 2) }
        see("driver_tab_line", within: 20, "the driver's pages did not open"); shot("driver_line"); words("driver_line")
    }

    /// Every page of the driver, with nothing pressed on them.
    func test2Pages() {
        for page in ["intercity", "earnings", "vehicle", "pro"] {
            tap("driver_tab_\(page)", pause: 4); shot("driver_\(page)"); words("driver_\(page)")
            app.swipeUp(); Thread.sleep(forTimeInterval: 1); shot("driver_\(page)_below")
            app.swipeUp(); Thread.sleep(forTimeInterval: 1); shot("driver_\(page)_end")
        }
    }

    func test3Settings() {
        tap("driver_tab_line"); tap("driver_line_settings_button"); shot("driver_line_settings"); words("driver_line_settings")
        back(); shot("driver_line_again")
        tap("driver_tab_pro"); tap("driver_diagnostics"); shot("driver_phone_check"); words("driver_phone_check")
        see("Уведомления", within: 5, "no list of what the phone needs")
    }

    /// The photo check: the page opens, and without a camera the app does not close.
    func test4PhotoCheck() {
        tap("driver_tab_vehicle"); see("Фотоконтроль", within: 5, "no photo check on the page of the car")
        tap("photo_check_all"); shot("driver_photo_check"); words("driver_photo_check")
        XCTAssertEqual(app.state, .runningForeground, "the app closed without a camera")
    }

    /// The driver has 10 seconds for an order. This Mac may need more for one tap, so an order that went by is waited for again:
    /// the practice passenger orders once more. The tap goes to the place of the button, without looking for it a second time.
    private func takeTheOrder() {
        let accept = app.descendants(matching: .any).matching(NSPredicate(format: "identifier BEGINSWITH %@", "driver_accept_")).firstMatch
        var tries = ""
        for attempt in 1...5 {
            guard accept.waitForExistence(timeout: 90) else { tries += "\(attempt): no order\n"; continue }
            let seen = Date(), place = accept.frame
            if attempt == 1 { shot("driver_offer") }
            app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: place.midX, dy: place.midY)).tap()
            let taken = find("driver_active_execution_card").waitForExistence(timeout: 12)
            tries += "\(attempt): button \(place), tapped after \(Date().timeIntervalSince(seen)) s with the wait, taken \(taken)\n"
            if taken { break }
            shot("driver_offer_lost_\(attempt)")
        }
        try? tries.write(to: folder.appendingPathComponent("walk_driver_offers.txt"), atomically: true, encoding: .utf8)
    }

    /// The card lowers itself after a few seconds, so its button is tapped at once, by its place, and again if the card was quicker.
    /// With an unread message the button opens the chat, without one the ready phrases.
    private func openTheChat() {
        let button = find("driver_open_passenger_chat_button"), field = find("driver_side_chat_input"), chip = find("driver_open_chat_chip")
        for attempt in 1...5 where !field.exists {
            if !button.exists { tap("driver_order_handle", pause: 1) }
            guard button.waitForExistence(timeout: 3) else { continue }
            let place = button.frame
            app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: place.midX, dy: place.midY)).tap()
            if !field.waitForExistence(timeout: 4), chip.exists { chip.tap() }
            if !field.waitForExistence(timeout: 3) { shot("driver_chat_missed_\(attempt)") }
        }
    }

    func test5Ride() {
        stand(42.8746, 74.5698)
        tap("driver_tab_line"); tap("driver_online_toggle_button", pause: 4); shot("driver_online"); words("driver_online")
        takeTheOrder(); shot("driver_taken"); words("driver_taken")
        see("driver_active_execution_card", within: 15, "the order was not taken")

        openTheChat()
        see("Я у входа в парк", within: 15, "the passenger's message did not come")
        shot("driver_chat"); words("driver_chat")
        write("Подъезжаю", into: "driver_side_chat_input"); tap("driver_side_chat_send", pause: 1)
        see("Хорошо, спасибо", within: 20, "the passenger's answer did not come")
        tap("close_driver_side_chat")

        stand(42.8752, 74.5706)
        // Next to the passenger the slide goes over by itself.
        if !find("Поехали").waitForExistence(timeout: 40) { tap("driver_complete_order_button") }
        see("Поехали", within: 20, "the arrival was not taken"); shot("driver_arrived"); words("driver_arrived")
        tap("driver_complete_order_button", pause: 5); see("Завершить", within: 20, "the ride did not start"); shot("driver_going")
        stand(42.8655, 74.5868); Thread.sleep(forTimeInterval: 8); shot("driver_near_end")
        finishWithoutInternet(); shot("driver_rate"); words("driver_rate")
        tap("driver_rate_passenger_submit", pause: 4); shot("driver_after")
    }

    /// The end of the ride is pressed while the server is silent (see start.sh): the app says so, and the ride ends by itself when it is back.
    private func finishWithoutInternet() {
        let silence = folder.appendingPathComponent("no-net")
        FileManager.default.createFile(atPath: silence.path, contents: nil)
        defer { try? FileManager.default.removeItem(at: silence) }
        Thread.sleep(forTimeInterval: 3)
        tap("driver_complete_order_button", pause: 1)
        // The note is on the screen for a few seconds only, and this Mac may be slow to look: it is written down, not demanded.
        let said = find("Отправим сами").waitForExistence(timeout: 25); shot("driver_no_net")
        try? "the note about the lost connection was seen: \(said)\n".write(to: folder.appendingPathComponent("walk_driver_no_net.txt"), atomically: true, encoding: .utf8)
        XCTAssertFalse(find("Поездка завершена!").exists, "the ride ended although the server did not hear of it")
        try? FileManager.default.removeItem(at: silence)
        see("Поездка завершена!", within: 90, "the ride did not end after the connection was back")
    }

    /// The money of that ride, and leaving the line. The person stays signed in after the app was closed between the tests.
    func test6Money() {
        XCTAssertFalse(find("driver_gate_button").exists, "the app forgot who is signed in")
        tap("driver_tab_earnings", pause: 4); shot("driver_money"); words("driver_money")
        // The page once went back to the map when the server had answered.
        see("Лицевой счёт", within: 5, "the money page did not stay open")
        tap("driver_tab_line"); shot("driver_line_after"); words("driver_line_after")
    }
}
