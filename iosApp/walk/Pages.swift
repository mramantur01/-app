import XCTest

/// What every check of the app needs: opening it, finding words and buttons, pictures.
class Pages: XCTestCase {
    let app = XCUIApplication()
    let phone = XCUIApplication(bundleIdentifier: "com.apple.springboard")
    let folder = URL(fileURLWithPath: ProcessInfo.processInfo.environment["OUT"] ?? NSTemporaryDirectory())

    /// Passes the iPhone's question about notifications and the greeting, which is shown until it is passed once.
    func open() {
        continueAfterFailure = true
        app.launch()
        let allow = phone.buttons["Разрешить"]
        if allow.waitForExistence(timeout: 8) { allow.tap() }
        let skip = find("Пропустить")
        if skip.waitForExistence(timeout: 6) { shot("greeting"); skip.tap() }
        Thread.sleep(forTimeInterval: 4)
    }

    /// A picture is only for looking at: when the Mac is too busy to take it, it is asked once more and the check goes on.
    func shot(_ name: String) {
        let place = folder.appendingPathComponent("walk_\(name).png")
        try? FileManager.default.removeItem(at: place)
        let options = XCTExpectedFailure.Options()
        options.isStrict = false
        for _ in 0..<2 where !FileManager.default.fileExists(atPath: place.path) {
            XCTExpectFailure("the Mac did not take the picture in time", options: options) {
                try? XCUIScreen.main.screenshot().pngRepresentation.write(to: place)
            }
        }
    }

    func find(_ words: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@ OR identifier == %@", words, words)).firstMatch
    }

    func tap(_ words: String, pause: TimeInterval = 3) {
        let element = find(words)
        for _ in 0..<4 where !(element.waitForExistence(timeout: 3) && element.isHittable) { app.swipeUp() }
        XCTAssertTrue(element.exists, "no «\(words)» on the page")
        if element.exists { element.tap() }
        Thread.sleep(forTimeInterval: pause)
    }

    /// The first tap after a cold start can get lost on GitHub's slow Mac: tap again once, and leave a note about it.
    func tap(_ words: String, opens next: String) {
        tap(words)
        if find(next).waitForExistence(timeout: 10) { return }
        try? "«\(words)» needed a second tap to open «\(next)»".write(to: folder.appendingPathComponent("walk_lost_tap.txt"), atomically: true, encoding: .utf8)
        tap(words)
    }

    /// "Куда едем?" on the main page. Writes down where the button stood: a page that moves under the finger loses the tap.
    func openSearch() {
        let button = find("home_search"), sheet = find("pick_dropoff_on_map")
        XCTAssertTrue(button.waitForExistence(timeout: 10), "no «home_search» on the page")
        var places = ""
        for attempt in 1...3 {
            places += "\(name) \(attempt): before \(button.frame)"
            button.tap()
            let opened = sheet.waitForExistence(timeout: 6)
            places += opened ? ", opened\n" : ", after \(button.exists ? "\(button.frame)" : "gone"), lost\n"
            if opened { break }
            shot("search_lost_\(attempt)")
        }
        let file = folder.appendingPathComponent("walk_search_taps.txt")
        let earlier = (try? String(contentsOf: file, encoding: .utf8)) ?? ""
        try? (earlier + places).write(to: file, atomically: true, encoding: .utf8)
        XCTAssertTrue(sheet.exists, "«Куда едем?» did not open the search")
        Thread.sleep(forTimeInterval: 2)
    }

    /// A button in a window of the iPhone itself, over the app. A window left open would take the taps of the next check.
    @discardableResult
    func answerPhone(_ button: String, within seconds: TimeInterval = 8, pause: TimeInterval = 3) -> Bool {
        let asked = phone.buttons[button]
        guard asked.waitForExistence(timeout: seconds) else { return false }
        asked.tap(); Thread.sleep(forTimeInterval: pause)
        return true
    }

    /// Google's own page must open over the app; nobody signs in there.
    func googlePage(_ name: String) {
        tap("sign_in_google", pause: 2); shot("\(name)_soon"); Thread.sleep(forTimeInterval: 3); shot(name)
        answerPhone("Продолжить"); Thread.sleep(forTimeInterval: 8); shot("\(name)_page"); words("\(name)_page")
        XCTAssertEqual(app.state, .runningForeground, "the app closed on the way to Google")
    }

    /// The iPhone's way back: a finger from the left edge.
    func back() {
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.0, dy: 0.5))
            .press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.85, dy: 0.5)))
        Thread.sleep(forTimeInterval: 2)
    }

    func words(_ name: String) {
        try? app.debugDescription.write(to: folder.appendingPathComponent("walk_\(name).txt"), atomically: true, encoding: .utf8)
    }

    /// The word about respect for the driver comes over the search after every order and goes with a tap anywhere.
    func respectNote(_ name: String) {
        let note = find("respect_note")
        XCTAssertTrue(note.waitForExistence(timeout: 25), "no word about respect after the order")
        Thread.sleep(forTimeInterval: 1); shot(name)
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.1, dy: 0.9)).tap(); Thread.sleep(forTimeInterval: 1)
        XCTAssertFalse(note.exists, "a tap did not close the word about respect")
    }

    /// With a destination chosen, the app opens the map for the pickup place: agree with the pin.
    /// The very first time it explains what to do with the pin.
    func pickedUpHere() {
        if find("pin_lesson_ok").waitForExistence(timeout: 6) { shot("pin_lesson"); tap("pin_lesson_ok") }
        XCTAssertTrue(find("Заберём вас отсюда").waitForExistence(timeout: 8), "the app did not ask where to pick up")
        shot("pin_pickup")
        tap("map_point_done", pause: 6)
    }
}
