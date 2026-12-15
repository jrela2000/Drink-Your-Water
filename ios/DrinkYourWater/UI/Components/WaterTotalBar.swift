import SwiftUI

/// "24 of 64 oz today" with a bar toward the daily goal.
struct WaterTotalBar: View {
    let totalML: Int
    let goalML: Int
    let unit: VolumeUnit

    private var fraction: Double { goalML > 0 ? min(Double(totalML) / Double(goalML), 1) : 0 }

    var body: some View {
        let reached = totalML >= goalML && goalML > 0
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .firstTextBaseline) {
                Image(systemName: "drop.fill").foregroundStyle(Palette.freshBlue)
                Text("\(unit.format(totalML)) of \(unit.format(goalML))")
                    .font(.headline)
                    .foregroundStyle(Palette.onSurface)
                Text("today")
                    .font(.subheadline)
                    .foregroundStyle(Palette.onSurfaceVariant)
                Spacer()
                if reached {
                    Text("Goal reached ✓")
                        .font(.caption.bold())
                        .foregroundStyle(Palette.confirmGreen)
                }
            }
            ProgressView(value: fraction)
                .tint(reached ? Palette.confirmGreen : Palette.freshBlue)
        }
        .card(Palette.surface)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(unit.format(totalML)) of \(unit.format(goalML)) water today\(reached ? ", goal reached" : "")")
    }
}
