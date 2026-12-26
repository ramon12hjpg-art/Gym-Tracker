import SwiftUI
import SwiftData

@main
struct GymTrackerApp: App {
    var body: some Scene {
        WindowGroup {
            RootView()
                .preferredColorScheme(.dark)
                .tint(Palette.green)
        }
        .modelContainer(for: [RoutineItem.self, Workout.self, WorkoutExercise.self, WorkoutSet.self, SetSegment.self, BodyEntry.self, Goal.self, ProgressPhoto.self])
    }
}

struct RootView: View {
    var body: some View {
        TabView {
            HomeView()
                .tabItem { Label("Inicio", systemImage: "house.fill") }
            RoutineView()
                .tabItem { Label("Rutina", systemImage: "calendar") }
            HistoryView()
                .tabItem { Label("Historial", systemImage: "clock.arrow.circlepath") }
            CatalogView()
                .tabItem { Label("Ejercicios", systemImage: "dumbbell.fill") }
            CommunityView()
                .tabItem { Label("Comunidad", systemImage: "person.2.fill") }
        }
    }
}
