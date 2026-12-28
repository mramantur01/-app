import XCTest

/// Walks through the pages a passenger sees and saves their pictures. It orders nothing and sends nothing:
/// the app is connected to the real database here.
final class Walk: Pages {
    override func setUp() { open() }

    func test1Home() {
        shot("home"); words("home")
        app.swipeUp(); Thread.sleep(forTimeInterval: 2); shot("home_below")
        app.swipeDown(); tap("theme_toggle"); shot("home_other_theme")
        tap("theme_toggle", pause: 1)
    }

    func test2Food() {
        tap("home_tile_food"); shot("food"); words("food")
        back(); shot("food_back")
        XCTAssertTrue(find("home_search").exists, "the way back did not lead home")
    }

    func test3Preorder() { tap("home_tile_preorder"); shot("preorder") }

    func test4Intercity() {
        tap("home_tile_intercity"); shot("intercity")
        tap("Направление"); shot("intercity_cities")
        let search = find("city_search")
        if search.exists { search.tap(); Thread.sleep(forTimeInterval: 2); shot("intercity_keyboard") }
    }

    /// Up to the page with the prices; the order button is not touched.
    func test5Search() {
        tap("home_search"); shot("search")
        tap("destination_search_input"); shot("search_keyboard")
        XCTAssertTrue(app.keyboards.firstMatch.waitForExistence(timeout: 5), "the keyboard did not open")
        if app.keyboards.count > 0 { app.typeText("Манаса 40") }
        Thread.sleep(forTimeInterval: 6); shot("search_typed"); words("search_typed")
        Thread.sleep(forTimeInterval: 7); shot("search_later")
    }

    /// The map with a pin in the middle: it must open where the passenger is. Then the app asks where to pick up.
    func test8Pin() {
        tap("home_search"); tap("pick_dropoff_on_map", pause: 6); shot("pin")
        tap("map_point_done", pause: 8); pickedUpHere(); shot("prices"); words("prices")
        XCTAssertTrue(find("сом").exists, "no price on the order page")
    }

    func test6Trips() { tap("Мои поездки"); shot("trips") }

    func test7Account() {
        tap("header_profile_button"); shot("account"); words("account")
        googlePage("sign_in_google")
    }

    /// This iPhone has no Apple account: the iPhone says so, and the app stays open and explains.
    func test7Apple() {
        tap("header_profile_button"); tap("Войти с Apple", pause: 2); shot("sign_in_apple")
        XCTAssertTrue(answerPhone("Закрыть", within: 15, pause: 0), "no window of Apple")
        // The message stays only for a few seconds: look for it at once.
        XCTAssertTrue(find("Не удалось войти через Apple").waitForExistence(timeout: 8), "the app did not say that the sign-in failed")
        shot("sign_in_apple_closed"); words("sign_in_apple_closed")
        XCTAssertEqual(app.state, .runningForeground, "the app closed after Apple's window")
    }

    /// "Home" typed by hand leads to its real place.
    func test9SavedHome() {
        tap("home_quick_home"); tap("address_edit_field", pause: 2); app.typeText("Манаса 40")
        Thread.sleep(forTimeInterval: 1); shot("home_typed"); tap("Сохранить", pause: 6); shot("home_saved")
        tap("home_quick_home", pause: 7); pickedUpHere(); shot("home_route"); words("home_route")
        XCTAssertTrue(find("Дом: Манаса 40").exists, "home did not become the destination")
    }

    /// An address the map does not know leads nowhere, and the app says so.
    func test9UnknownWork() {
        tap("home_quick_work"); tap("address_edit_field", pause: 2); app.typeText("Выдуманная 777")
        tap("Сохранить", pause: 1)
        XCTAssertTrue(find("на карте его не нашли").waitForExistence(timeout: 15), "the app did not say that the saved address is unknown")
        shot("work_unknown")
        tap("home_quick_work", pause: 1)
        XCTAssertTrue(find("Не нашли на карте: Выдуманная 777").waitForExistence(timeout: 15), "the app did not say that the address was not found")
        shot("work_nowhere"); words("work_nowhere"); Thread.sleep(forTimeInterval: 3)
        XCTAssertFalse(find("Точка А: где вас забрать?").exists, "a made-up address became a destination")
        XCTAssertFalse(find("Работа: Выдуманная").exists, "a made-up address became a destination")
        XCTAssertTrue(find("home_quick_work").exists || find("destination_search_input").exists, "the app is not on a page it should be on")
    }
}
