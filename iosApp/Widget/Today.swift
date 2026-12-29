import CoreMotion
import WidgetKit

/// What the widget shows at one moment.
struct Today: TimelineEntry {
    var date: Date
    /// Nil while nobody uses the app.
    var steps: Int?
    var goal = 8_000
    var yesterday: Int?
    var usual: Int?
    /// "of 8,000 steps" in the language of the app
    var caption: String?
    var closed = ""
    var separator = "\u{2009}"
    /// What the person has chosen in the app. Nil when it follows the system.
    var dark: Bool?

    static let example = Today(date: Date(), steps: 6_480, yesterday: 5_600, usual: 4_900)

    var number: String {
        guard let steps else { return "Qadam" }
        let digits = String(steps)
        guard digits.count > 3 else { return digits }
        return "\(digits.dropLast(3))\(separator)\(digits.suffix(3))"
    }

    /// The same day, seen from the first moment of the next one.
    func emptied(at midnight: Date) -> Today {
        var next = self
        next.date = midnight
        if steps != nil { next.steps = 0 }
        next.yesterday = nil
        next.usual = nil
        return next
    }

    /// The app's books up to its last look, and from there on the motion chip.
    static func now() async -> Today {
        let now = Date()
        let calendar = Calendar.current
        let midnight = calendar.startOfDay(for: now)
        var today = Today(date: now)
        guard let note = Note.read() else {
            // The app has not been opened yet, or its signature does not let it share a folder with the widget.
            today.steps = await Chip.steps(from: midnight, to: now)
            return today
        }
        today.closed = note.closed
        today.separator = note.separator
        today.dark = note.dark
        guard let goal = note.goal else { return today }
        today.goal = goal
        today.caption = note.ofGoal

        let clock = calendar.dateComponents([.year, .month, .day, .hour, .minute], from: now)
        let isOfToday = note.date == String(format: "%04d-%02d-%02d", clock.year ?? 0, clock.month ?? 0, clock.day ?? 0)
        var steps = isOfToday ? note.steps ?? 0 : 0
        if let readUntil = note.readUntil {
            steps += await Chip.steps(from: max(midnight, Date(timeIntervalSince1970: readUntil)), to: now) ?? 0
        }
        today.steps = steps

        // As in Race.kt: an even pace within the running hour.
        func byNow(_ hours: [Int]) -> Int {
            let hour = clock.hour ?? 0
            return hours.prefix(hour).reduce(0, +) + (hour < hours.count ? hours[hour] * (clock.minute ?? 0) / 60 : 0)
        }
        today.usual = note.usual.map(byNow)
        if isOfToday {
            today.yesterday = note.yesterday.map(byNow)
        } else if let from = calendar.date(byAdding: .day, value: -1, to: midnight), let to = calendar.date(byAdding: .day, value: -1, to: now) {
            today.yesterday = await Chip.steps(from: from, to: to)
        }
        return today
    }
}

/// Written by WidgetNote.kt whenever the app is left and whenever it was woken in the background.
struct Note: Decodable {
    let closed: String
    let separator: String
    let dark: Bool?
    let date: String?
    let steps: Int?
    let goal: Int?
    let ofGoal: String?
    /// Seconds since 1970. Nil while counting is switched off.
    let readUntil: Double?
    let yesterday: [Int]?
    let usual: [Int]?

    static func read() -> Note? {
        guard let folder = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: "group.uz.qadam.app"),
              let data = try? Data(contentsOf: folder.appendingPathComponent("today.json"))
        else { return nil }
        return try? JSONDecoder().decode(Note.self, from: data)
    }
}

/// The motion chip counts on its own, and the widget may ask it as soon as the person has allowed the app to.
enum Chip {
    private static let chip = CMPedometer()

    static func steps(from: Date, to: Date) async -> Int? {
        guard CMPedometer.authorizationStatus() == .authorized, from < to else { return nil }
        return await withCheckedContinuation { waiting in
            chip.queryPedometerData(from: from, to: to) { data, _ in
                waiting.resume(returning: data?.numberOfSteps.intValue)
            }
        }
    }
}
