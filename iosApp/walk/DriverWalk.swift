import XCTest

/// What a driver sees before the sign-in. The app is connected to the real database here: nobody signs in, nothing is sent.
final class DriverWalk: Pages {
    override func setUp() { open() }

    func test1Gate() {
        shot("driver_gate"); words("driver_gate")
        tap("driver_gate_button", opens: "sign_in_google"); shot("driver_sign_in"); words("driver_sign_in")
        googlePage("driver_google")
    }
}
