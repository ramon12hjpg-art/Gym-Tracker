import SwiftUI
import SwiftData
import UniformTypeIdentifiers

struct SettingsView: View {
    @Environment(\.modelContext) private var context
    @State private var confirmImport = false
    @State private var choosingFile = false
    @State private var message: String?
    @AppStorage("restSeconds") private var restSeconds = 90
    @AppStorage("keepScreenOn") private var keepScreenOn = true
    @AppStorage(RestAlert.enabledKey) private var restAlertOn = true
    @AppStorage(WeightUnit.key) private var weightUnit = "kg"
    @AppStorage(WorkoutReminder.enabledKey) private var reminderOn = false
    @AppStorage(WorkoutReminder.minutesKey) private var reminderMinutes = WorkoutReminder.defaultMinutes
    @AppStorage(AppLock.enabledKey) private var lockOn = false
    @State private var exportURL: URL?
    @State private var exporting = false

    var body: some View {
        List {
            Section {
                Button {
                    exporting = true
                    do {
                        exportURL = try BackupExport.makeZip(context: context)
                    } catch {
                        message = "No se pudo crear el respaldo: \(error.localizedDescription)"
                    }
                    exporting = false
                } label: {
                    Label(exporting ? "Creando respaldo…" : "Exportar respaldo", systemImage: "square.and.arrow.up")
                }
                .disabled(exporting)
                Button { confirmImport = true } label: {
                    Label("Importar respaldo", systemImage: "square.and.arrow.down")
                }
            } header: {
                Text("Tus datos")
            } footer: {
                Text("El respaldo es un ZIP con todo (rutina, historial, cuerpo, objetivos, fotos y ejercicios propios) en el mismo formato que la app de Android: puedes importarlo en Android o en otro iPhone. Para traer tus datos de Android, exporta allá el respaldo, pásalo al iPhone (Archivos, iCloud o correo) e impórtalo aquí.")
            }
            Section {
                Toggle("Recordatorio de entrenamiento", isOn: $reminderOn)
                    .onChange(of: reminderOn) { _, on in
                        Task {
                            let allowed = on ? await WorkoutReminder.requestPermission() : true
                            if !allowed {
                                reminderOn = false
                                message = "Activa las notificaciones de Gym Tracker en Ajustes del iPhone para recibir el recordatorio."
                            }
                            await WorkoutReminder.reschedule(context: context)
                        }
                    }
                if reminderOn {
                    DatePicker("Hora", selection: Binding(get: {
                        Calendar.current.startOfDay(for: .now).addingTimeInterval(Double(reminderMinutes) * 60)
                    }, set: { date in
                        let parts = Calendar.current.dateComponents([.hour, .minute], from: date)
                        reminderMinutes = (parts.hour ?? 18) * 60 + (parts.minute ?? 0)
                        Task { await WorkoutReminder.reschedule(context: context) }
                    }), displayedComponents: .hourAndMinute)
                }
            } header: {
                Text("Recordatorio")
            } footer: {
                Text("Te avisa los días con rutina si aún no entrenaste.")
            }
            if AppLock.available || lockOn {
                Section {
                    Toggle("Bloquear con Face ID o código", isOn: Binding(get: { lockOn }, set: { new in
                        Task { if await AppLock.shared.confirm() { lockOn = new } }
                    }))
                } header: {
                    Text("Privacidad")
                } footer: {
                    Text("Pide Face ID, Touch ID o el código del iPhone al abrir la app o al volver después de un minuto.")
                }
            }
            Section {
                NavigationLink { ProfileDataView() } label: { Label("Mis datos", systemImage: "person.text.rectangle") }
            }
            Section {
                Picker("Unidad de peso", selection: $weightUnit) {
                    Text("Kilos (kg)").tag("kg")
                    Text("Libras (lb)").tag("lb")
                }
                Stepper(restSeconds == 0 ? "Sin descanso" : "Descanso: \(restSeconds / 60):\(String(format: "%02d", restSeconds % 60))",
                        value: $restSeconds, in: 0...600, step: 15)
                Toggle("Aviso de descanso en segundo plano", isOn: $restAlertOn)
                Toggle("Pantalla encendida al entrenar", isOn: $keepScreenOn)
            } header: {
                Text("Entrenamiento")
            } footer: {
                Text("Al marcar una serie empieza la cuenta del descanso. Con el aviso, si sales de la app o bloqueas el iPhone te llega una notificación al terminar el descanso. Con la pantalla encendida el iPhone no se bloquea mientras tienes abierto el entrenamiento.")
            }
            Section("Acerca de") {
                LabeledContent("Versión", value: Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "")
                Text("Ejercicios e imágenes: free-exercise-db (dominio público). Mapa anatómico: react-native-body-highlighter (MIT).")
                    .font(.footnote).foregroundStyle(Palette.muted)
            }
        }
        .navigationTitle("Ajustes")
        .sheet(item: Binding(get: { exportURL.map(ExportFile.init) }, set: { if $0 == nil { exportURL = nil } })) { file in
            ShareSheet(url: file.url)
        }
        .alert("Importar respaldo", isPresented: $confirmImport) {
            Button("Cancelar", role: .cancel) {}
            Button("Elegir archivo") { choosingFile = true }
        } message: {
            Text("La rutina, el historial y, si el respaldo los trae, los registros corporales y los objetivos de este iPhone se reemplazarán por los del respaldo. Los récords guardados a mano también se reemplazan si el respaldo trae alguno. Las fotos y los ejercicios propios se agregan sin borrar los que ya tienes. Si quieres conservar lo actual, exporta antes un respaldo.")
        }
        .fileImporter(isPresented: $choosingFile, allowedContentTypes: [.zip]) { result in
            switch result {
            case .success(let url):
                do {
                    let summary = try AndroidImport.run(url: url, context: context)
                    var text = "Se importaron \(summary.workouts) entrenamientos (\(summary.sets) series), \(summary.routineItems) ejercicios de rutina, \(summary.bodyEntries) registros corporales, \(summary.goals) objetivos, \(summary.photos) fotos, \(summary.customExercises) ejercicios propios y \(summary.records) récords guardados."
                    if summary.skippedRoutine > 0 {
                        text += " \(summary.skippedRoutine) ejercicios de la rutina no se encontraron en el respaldo y se omitieron."
                    }
                    message = text
                } catch {
                    message = "No se pudo importar: \(error.localizedDescription)"
                }
            case .failure(let error):
                message = "No se pudo abrir el archivo: \(error.localizedDescription)"
            }
        }
        .alert("Importar respaldo", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) {
            Button("Aceptar", role: .cancel) {}
        } message: {
            Text(message ?? "")
        }
    }
}

private struct ExportFile: Identifiable {
    let url: URL
    var id: String { url.path }
}
