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

    var body: some View {
        List {
            Section {
                Button { confirmImport = true } label: {
                    Label("Importar respaldo de Android", systemImage: "square.and.arrow.down")
                }
            } header: {
                Text("Tus datos")
            } footer: {
                Text("En la app de Android ve a Ajustes y exporta un respaldo ZIP; pásalo al iPhone (Archivos, iCloud o correo) y elígelo aquí. Se importan la rutina, el historial de entrenamientos, los registros corporales, los objetivos y las fotos de progreso.")
            }
            Section {
                Stepper(restSeconds == 0 ? "Sin descanso" : "Descanso: \(restSeconds / 60):\(String(format: "%02d", restSeconds % 60))",
                        value: $restSeconds, in: 0...600, step: 15)
                Toggle("Pantalla encendida al entrenar", isOn: $keepScreenOn)
            } header: {
                Text("Entrenamiento")
            } footer: {
                Text("Al marcar una serie empieza la cuenta del descanso. Con la pantalla encendida el iPhone no se bloquea mientras tienes abierto el entrenamiento.")
            }
            Section("Acerca de") {
                LabeledContent("Versión", value: Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "")
                Text("Ejercicios e imágenes: free-exercise-db (dominio público). Mapa anatómico: react-native-body-highlighter (MIT).")
                    .font(.footnote).foregroundStyle(Palette.muted)
            }
        }
        .navigationTitle("Ajustes")
        .alert("Importar respaldo", isPresented: $confirmImport) {
            Button("Cancelar", role: .cancel) {}
            Button("Elegir archivo") { choosingFile = true }
        } message: {
            Text("La rutina, el historial y, si el respaldo los trae, los registros corporales y los objetivos de este iPhone se reemplazarán por los del respaldo. Las fotos se agregan sin borrar las que ya tienes.")
        }
        .fileImporter(isPresented: $choosingFile, allowedContentTypes: [.zip]) { result in
            switch result {
            case .success(let url):
                do {
                    let summary = try AndroidImport.run(url: url, context: context)
                    var text = "Se importaron \(summary.workouts) entrenamientos (\(summary.sets) series), \(summary.routineItems) ejercicios de rutina, \(summary.bodyEntries) registros corporales, \(summary.goals) objetivos, \(summary.photos) fotos y \(summary.customExercises) ejercicios propios."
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
