import Foundation
import SwiftData
import SwiftUI
import UserNotifications
import LocalAuthentication

/// Recordatorio de entrenamiento: aviso a la hora elegida los días con rutina si aún no entrenaste.
/// iOS no deja revisar en segundo plano, así que se programan los próximos 14 días y se vuelven a
/// programar al abrir la app y al terminar un entrenamiento (hoy se omite si ya entrenaste).
enum WorkoutReminder {
    static let enabledKey = "reminder.enabled"
    static let minutesKey = "reminder.minutes" // minutos desde la medianoche
    static let defaultMinutes = 18 * 60
    private static let prefix = "gymtracker.reminder."

    static var enabled: Bool { UserDefaults.standard.bool(forKey: enabledKey) }
    static var minutes: Int { UserDefaults.standard.object(forKey: minutesKey) as? Int ?? defaultMinutes }

    static func requestPermission() async -> Bool {
        (try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound])) ?? false
    }

    @MainActor
    static func reschedule(context: ModelContext) async {
        let center = UNUserNotificationCenter.current()
        let pending = await center.pendingNotificationRequests().map(\.identifier).filter { $0.hasPrefix(prefix) }
        center.removePendingNotificationRequests(withIdentifiers: pending)
        guard enabled else { return }

        let routine = (try? context.fetch(FetchDescriptor<RoutineItem>())) ?? []
        let days = Set(routine.map(\.day))
        guard !days.isEmpty else { return }
        let finished = (try? context.fetch(FetchDescriptor<Workout>(predicate: #Predicate { $0.finishedAt != nil }))) ?? []
        let calendar = Calendar.current
        let trainedToday = finished.contains { calendar.isDateInToday($0.startedAt) }

        for offset in 0..<14 {
            guard let date = calendar.date(byAdding: .day, value: offset, to: calendar.startOfDay(for: .now)),
                  let fire = calendar.date(byAdding: .minute, value: minutes, to: date),
                  fire > .now else { continue }
            if offset == 0 && trainedToday { continue }
            // App: 1 = lunes … 7 = domingo. Calendar: 1 = domingo … 7 = sábado.
            let weekday = calendar.component(.weekday, from: date)
            let appDay = weekday == 1 ? 7 : weekday - 1
            guard days.contains(appDay) else { continue }
            let content = UNMutableNotificationContent()
            content.title = "Hoy toca entrenar"
            content.body = "Tu rutina de hoy te espera."
            content.sound = .default
            let components = calendar.dateComponents([.year, .month, .day, .hour, .minute], from: fire)
            let request = UNNotificationRequest(identifier: prefix + Challenges.text(date), content: content,
                                                trigger: UNCalendarNotificationTrigger(dateMatching: components, repeats: false))
            try? await center.add(request)
        }
    }
}

/// Bloqueo con Face ID, Touch ID o el código del iPhone al abrir la app o al volver después de un minuto.
@MainActor @Observable
final class AppLock {
    static let shared = AppLock()
    static let enabledKey = "lock.enabled"

    var locked = UserDefaults.standard.bool(forKey: AppLock.enabledKey)
    private var backgroundAt: Date?

    var enabled: Bool { UserDefaults.standard.bool(forKey: AppLock.enabledKey) }

    static var available: Bool {
        LAContext().canEvaluatePolicy(.deviceOwnerAuthentication, error: nil)
    }

    func didEnterBackground() { backgroundAt = .now }

    func didBecomeActive() {
        guard enabled else {
            locked = false
            return
        }
        if let backgroundAt, Date.now.timeIntervalSince(backgroundAt) > 60 { locked = true }
        backgroundAt = nil
    }

    func unlock() async {
        let context = LAContext()
        let ok = (try? await context.evaluatePolicy(.deviceOwnerAuthentication, localizedReason: "Desbloquear Gym Tracker")) ?? false
        if ok { locked = false }
    }

    /// Confirma con Face ID antes de activar o desactivar el bloqueo.
    func confirm() async -> Bool {
        (try? await LAContext().evaluatePolicy(.deviceOwnerAuthentication, localizedReason: "Confirmar el bloqueo de la app")) ?? false
    }
}

struct LockScreen: View {
    let lock: AppLock

    var body: some View {
        ZStack {
            Palette.background.ignoresSafeArea()
            VStack(spacing: 16) {
                Image(systemName: "lock.fill").font(.system(size: 44)).foregroundStyle(Palette.muted)
                Text("Gym Tracker está bloqueada").font(.headline)
                Button {
                    Task { await lock.unlock() }
                } label: {
                    Text("Desbloquear").frame(minWidth: 180, minHeight: 44)
                }
                .buttonStyle(.borderedProminent)
                .foregroundStyle(Color.black)
            }
        }
        .task { await lock.unlock() }
    }
}

/// Hoja del sistema para compartir o guardar un archivo.
struct ShareSheet: UIViewControllerRepresentable {
    let url: URL
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: [url], applicationActivities: nil)
    }
    func updateUIViewController(_ controller: UIActivityViewController, context: Context) {}
}

/// Aviso de fin de descanso con la app en segundo plano o el iPhone bloqueado (con la app abierta
/// lo muestra la barra de descanso). Se reprograma al sumar o quitar 15 s y se cancela al saltarlo.
enum RestAlert {
    static let enabledKey = "restAlert.enabled"
    private static let id = "gymtracker.rest"

    static var enabled: Bool { UserDefaults.standard.object(forKey: enabledKey) as? Bool ?? true }

    static func schedule(_ end: Date?) {
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: [id])
        guard let end, enabled else { return }
        let seconds = end.timeIntervalSinceNow
        guard seconds > 1 else { return }
        Task {
            let settings = await center.notificationSettings()
            if settings.authorizationStatus == .notDetermined {
                _ = try? await center.requestAuthorization(options: [.alert, .sound])
            }
            let content = UNMutableNotificationContent()
            content.title = "Descanso terminado"
            content.body = "Sigue con la siguiente serie."
            content.sound = .default
            let request = UNNotificationRequest(identifier: id, content: content,
                                                trigger: UNTimeIntervalNotificationTrigger(timeInterval: seconds, repeats: false))
            try? await center.add(request)
        }
    }
}
