import SwiftUI

struct ContentView: View {
    var body: some View {
        VStack(spacing: 12) {
            Text("workowonInsta")
                .font(.largeTitle.bold())
            Text("Connect · Share · Belong")
                .foregroundStyle(.secondary)
            Text("iOS app scaffold")
                .font(.footnote)
                .foregroundStyle(.tertiary)
        }
        .padding()
    }
}
