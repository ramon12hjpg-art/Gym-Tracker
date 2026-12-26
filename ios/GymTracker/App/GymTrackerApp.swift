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
        .modelContainer(for: [RoutineItem.self, Workout.self, WorkoutExercise.self, WorkoutSet.self, SetSegment.self, BodyEntry.self, Goal.self, ProgressPhoto.self, CustomExercise.self, ExercisePrefs.self, PersonalRecord.self])
    }
}

struct RootView: View {
    @Environment(\.modelContext) private var context
    @Query private var customExercises: [CustomExercise]
    @Environment(\.scenePhase) private var scenePhase
    @State private var lock = AppLock.shared
    @Query private var bodyEntries: [BodyEntry]
    @State private var askProfile = false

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
        // Mantiene al día la búsqueda por clave de los ejercicios propios.
        .task(id: customExercises.count) { Catalog.refreshCustom(context) }
        // "Tus datos" es obligatoria al empezar (o una vez al abrir la app si falta algo).
        .task { askProfile = !ProfileRules.isComplete(entries: bodyEntries) }
        .fullScreenCover(isPresented: Binding(get: { askProfile && !(lock.locked && lock.enabled) }, set: { askProfile = $0 })) {
            NavigationStack { ProfileDataView(required: true) }
        }
        .overlay {
            if lock.locked && lock.enabled { LockScreen(lock: lock) }
        }
        .onChange(of: scenePhase) { _, phase in
            switch phase {
            case .background: lock.didEnterBackground()
            case .active:
                lock.didBecomeActive()
                Task { await WorkoutReminder.reschedule(context: context) }
            default: break
            }
        }
    }
}
