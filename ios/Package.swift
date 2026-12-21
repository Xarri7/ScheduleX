// swift-tools-version: 5.9
import PackageDescription
let package = Package(name: "ScheduleX", platforms: [.macOS(.v13), .iOS(.v17)], targets: [
    .target(name: "ScheduleCore", path: "Core"),
    .testTarget(name: "ScheduleCoreTests", dependencies: ["ScheduleCore"], path: "Tests")
])
