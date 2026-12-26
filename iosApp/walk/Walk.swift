import XCTest

/// Walks through the pages a passenger sees and saves their pictures. It orders nothing and sends nothing.
final class Walk: XCTestCase {
    private let app = XCUIApplication()
    private let phone = XCUIApplication(bundleIdentifier: "com.apple.springboard")
    private let folder = URL(fileURLWithPath: ProcessInfo.processInfo.environment["OUT"] ?? NSTemporaryDirectory())

    override func setUp() {
        continueAfterFailure = true
        app.launch()
        // The iPhone's own question about notifications.
        let allow = phone.buttons["Разрешить"]
        if allow.waitForExistence(timeout: 8) { allow.tap() }
        Thread.sleep(forTimeInterval: 3)
    }

    private func shot(_ name: String) {
        try? XCUIScreen.main.screenshot().pngRepresentation.write(to: folder.appendingPathComponent("walk_\(name).png"))
    }

    private func find(_ words: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@ OR identifier == %@", words, words)).firstMatch
    }

    private func tap(_ words: String, pause: TimeInterval = 3) {
        let element = find(words)
        for _ in 0..<4 where !(element.waitForExistence(timeout: 3) && element.isHittable) { app.swipeUp() }
        XCTAssertTrue(element.exists, "no «\(words)» on the page")
        if element.exists { element.tap() }
        Thread.sleep(forTimeInterval: pause)
    }

    /// The iPhone's way back: a finger from the left edge.
    private func back() {
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.0, dy: 0.5))
            .press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.85, dy: 0.5)))
        Thread.sleep(forTimeInterval: 2)
    }

    private func words(_ name: String) {
        try? app.debugDescription.write(to: folder.appendingPathComponent("walk_\(name).txt"), atomically: true, encoding: .utf8)
    }

    func test1Home() {
        shot("home"); words("home")
        app.swipeUp(); Thread.sleep(forTimeInterval: 2); shot("home_below")
    }

    func test2Food() {
        tap("Еда"); shot("food")
        back(); shot("food_back")
        XCTAssertTrue(find("Куда едем?").exists, "the way back did not lead home")
    }

    func test3Preorder() { tap("Предзаказ"); shot("preorder") }

    func test4Intercity() { tap("Межгород"); shot("intercity") }

    func test5Search() {
        tap("Куда едем?"); shot("search")
        app.typeText("Манаса"); Thread.sleep(forTimeInterval: 5); shot("search_typed")
    }

    func test6Trips() { tap("Мои поездки"); shot("trips") }
}
