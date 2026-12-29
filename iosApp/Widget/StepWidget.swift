import SwiftUI
import WidgetKit

/// Today's ring on the home screen and on the locked one, as on Android.
@main
struct StepWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "uz.qadam.app.today", provider: Provider()) { TodayView(today: $0) }
            .configurationDisplayName("Qadam")
            .description("widget_about")
            .supportedFamilies([.systemSmall, .systemMedium, .accessoryCircular])
    }
}

struct Provider: TimelineProvider {
    func placeholder(in context: Context) -> Today { .example }

    func getSnapshot(in context: Context, completion: @escaping (Today) -> Void) {
        if context.isPreview {
            completion(.example)
        } else {
            Task { completion(await Today.now()) }
        }
    }

    /// The system lets a widget look about every twenty minutes. Midnight has a picture of its own, in case the next look is late.
    func getTimeline(in context: Context, completion: @escaping (Timeline<Today>) -> Void) {
        Task {
            let now = await Today.now()
            let calendar = Calendar.current
            let midnight = calendar.date(byAdding: .day, value: 1, to: calendar.startOfDay(for: now.date)) ?? now.date.addingTimeInterval(86_400)
            let next = min(now.date.addingTimeInterval(20 * 60), midnight)
            completion(Timeline(entries: [now, now.emptied(at: midnight)], policy: .after(next)))
        }
    }
}

struct TodayView: View {
    let today: Today
    @Environment(\.widgetFamily) private var family
    @Environment(\.colorScheme) private var scheme

    private var shades: Shades { Shades(dark: today.dark ?? (scheme == .dark)) }

    var body: some View {
        GeometryReader { space in
            let side = min(space.size.width, space.size.height)
            if family == .systemMedium {
                HStack(spacing: side * 0.12) {
                    ZStack {
                        Ring(today: today, shades: shades)
                        if let steps = today.steps {
                            Text("\(steps * 100 / max(today.goal, 1))%").font(.painted(side * 0.2))
                        }
                    }
                    .frame(width: side, height: side)
                    VStack(alignment: .leading, spacing: 0) {
                        Text(today.number).font(.painted(side * 0.44)).minimumScaleFactor(0.3)
                        Text(today.caption ?? today.closed).font(.plain(14)).lineLimit(3).minimumScaleFactor(0.8)
                    }
                    Spacer(minLength: 0)
                }
            } else {
                ZStack {
                    Ring(today: today, shades: shades)
                    VStack(spacing: 0) {
                        Text(today.number).font(.painted(side * 0.4)).minimumScaleFactor(0.2).lineLimit(1)
                        // Left out when it would touch the tiles.
                        ViewThatFits(in: .horizontal) {
                            if let caption = today.caption { Text(caption).font(.plain(max(12, side * 0.06))).lineLimit(1) }
                            EmptyView()
                        }
                    }
                    .frame(width: side * Ring.room)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .foregroundColor(shades.chalk)
        .ground(shades.lapis)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(today.steps == nil ? today.closed : [today.number, today.caption].compactMap { $0 }.joined(separator: ", "))
    }
}

private extension View {
    @ViewBuilder func ground(_ color: Color) -> some View {
        if #available(iOS 17, *) {
            containerBackground(color, for: .widget)
        } else {
            padding(16).background(color)
        }
    }
}

private extension Font {
    static func painted(_ size: CGFloat) -> Font { .custom("FiraSansExtraCondensed-ExtraBold", fixedSize: size) }
    static func plain(_ size: CGFloat) -> Font { .custom("Onest-Regular", fixedSize: size) }
}
