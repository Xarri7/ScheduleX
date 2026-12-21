// swift-tools-version: 5.9
import PackageDescription
let package = Package(name: "ScheduleX", targets: [
    .target(name: "ScheduleCore", path: "Core"),
    .testTarget(name: "ScheduleCoreTests", dependencies: ["ScheduleCore"], path: "Tests")
])
