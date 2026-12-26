import SwiftUI
import SwiftData

/// Mis retos: crear uno, unirme con código y ver mi avance. El avance lo calcula este iPhone.
struct ChallengesView: View {
    @Query(sort: \Workout.startedAt, order: .reverse) private var workouts: [Workout]
    @State private var mine: [MyChallenge] = []
    @State private var loaded = false
    @State private var error: String?
    @State private var creating = false
    @State private var joining = false

    var body: some View {
        List {
            Section {
                HStack {
                    Button("Crear reto") { creating = true }
                        .buttonStyle(.borderedProminent)
                        .foregroundStyle(Color.black)
                        .frame(maxWidth: .infinity)
                    Button("Unirme con código") { joining = true }
                        .buttonStyle(.bordered)
                        .frame(maxWidth: .infinity)
                }
            } footer: {
                Text("Compite con tus amigos en días entrenados o volumen. Solo se sube el número, nunca tus entrenamientos.")
            }
            Section {
                if let error {
                    Text(error).foregroundStyle(Palette.red)
                } else if loaded && mine.isEmpty {
                    Text("Todavía no estás en ningún reto.").foregroundStyle(Palette.muted)
                }
                ForEach(mine) { item in
                    NavigationLink {
                        ChallengeDetailView(challengeId: item.challenge.id, memberId: item.memberId) { Task { await load() } }
                    } label: {
                        VStack(alignment: .leading, spacing: 3) {
                            Text(item.challenge.title).font(.headline)
                            Text([item.challenge.metric?.label, Challenges.periodLabel(item.challenge.starts, item.challenge.ends),
                                  Challenges.statusLabel(item.challenge)].compactMap { $0 }.joined(separator: " · "))
                                .font(.subheadline).foregroundStyle(Palette.muted)
                            Text("Tú: \(Challenges.value(item.challenge.metric, item.myValue))")
                                .font(.subheadline).foregroundStyle(Palette.green)
                        }
                    }
                }
            } header: {
                SectionLabel("Mis retos")
            }
        }
        .overlay { if !loaded && error == nil { ProgressView() } }
        .refreshable { await load() }
        .task { if !loaded { await load() } }
        .navigationTitle("Retos")
        .navigationBarTitleDisplayMode(.inline)
        .sheet(isPresented: $creating) {
            NavigationStack { CreateChallengeView(workouts: workouts) { Task { await load() } } }
        }
        .sheet(isPresented: $joining) {
            NavigationStack { JoinChallengeView(workouts: workouts) { Task { await load() } } }
        }
    }

    private func load() async {
        do {
            mine = try await SocialService.syncMyChallenges(workouts: workouts)
            error = nil
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
        loaded = true
    }
}

struct CreateChallengeView: View {
    let workouts: [Workout]
    var onCreated: () -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var title = ""
    @State private var metric: ChallengeMetric = .days
    @State private var period: ChallengePeriod = .thisMonth
    @State private var target = ""
    @State private var busy = false
    @State private var error: String?

    var body: some View {
        let (starts, ends) = Challenges.dates(period)
        Form {
            Section {
                VStack(alignment: .leading, spacing: 4) {
                    TextField("Nombre del reto", text: $title)
                    if !title.isEmpty, let titleError = Challenges.titleError(title) {
                        Text(titleError).font(.caption).foregroundStyle(Palette.red)
                    }
                }
                Picker("¿Qué cuenta?", selection: $metric) {
                    ForEach(ChallengeMetric.allCases) { Text($0.label).tag($0) }
                }
                Picker("Fechas", selection: $period) {
                    ForEach(ChallengePeriod.allCases) { Text($0.label).tag($0) }
                }
                TextField(metric == .days ? "Meta en días (opcional)" : "Meta en kg (opcional)", text: $target)
                    .keyboardType(.numberPad)
                    .onChange(of: target) { _, new in target = String(new.filter(\.isNumber).prefix(9)) }
            } footer: {
                Text(Challenges.periodLabel(starts, ends))
            }
            if let error {
                Section { Text(error).foregroundStyle(Palette.red) }
            }
        }
        .navigationTitle("Crear reto")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) {
                if busy {
                    ProgressView()
                } else {
                    Button("Crear") { Task { await create() } }.disabled(Challenges.titleError(title) != nil)
                }
            }
        }
    }

    private func create() async {
        busy = true
        error = nil
        do {
            _ = try await SocialService.createChallenge(title: title, metric: metric, target: Double(target) ?? 0,
                                                        period: period, workouts: workouts)
            onCreated()
            dismiss()
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
        busy = false
    }
}

struct JoinChallengeView: View {
    let workouts: [Workout]
    var onJoined: () -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var code = ""
    @State private var busy = false
    @State private var error: String?

    var body: some View {
        Form {
            Section {
                TextField("Código de 6 caracteres", text: $code)
                    .textInputAutocapitalization(.characters)
                    .autocorrectionDisabled()
                    .font(.title3.monospaced())
                    .onChange(of: code) { _, new in
                        let clean = Challenges.normalizeCode(new)
                        if clean != new { code = clean }
                    }
            } footer: {
                Text("Pídele el código a quien creó el reto.")
            }
            if let error {
                Section { Text(error).foregroundStyle(Palette.red) }
            }
        }
        .navigationTitle("Unirme a un reto")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) {
                if busy {
                    ProgressView()
                } else {
                    Button("Unirme") { Task { await join() } }.disabled(code.count != Challenges.codeLength)
                }
            }
        }
    }

    private func join() async {
        busy = true
        error = nil
        do {
            let challenge = try await SocialService.challengeByCode(code)
            let mine = try await SocialService.myChallenges()
            if mine.contains(where: { $0.challenge.id == challenge.id }) {
                error = "Ya estás en este reto"
            } else {
                try await SocialService.joinChallenge(challenge, workouts: workouts)
                onJoined()
                dismiss()
            }
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
        busy = false
    }
}

/// Tabla de un reto, su código para invitar y salir o eliminarlo.
struct ChallengeDetailView: View {
    let challengeId: String
    let memberId: String
    var onChanged: () -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var challenge: Challenge?
    @State private var members: [ChallengeMember] = []
    @State private var error: String?
    @State private var busy = false
    @State private var confirmLeave = false
    @State private var confirmDelete = false

    private var isCreator: Bool { challenge?.creatorId == AccountStore.shared.session?.userId }

    var body: some View {
        List {
            if let error {
                Section {
                    Text(error).foregroundStyle(Palette.red)
                    Button("Reintentar") { Task { await load() } }
                }
            }
            if let challenge {
                Section {
                    VStack(alignment: .leading, spacing: 6) {
                        Text(challenge.title).font(.title3.bold())
                        Text([challenge.metric?.label, Challenges.periodLabel(challenge.starts, challenge.ends),
                              Challenges.statusLabel(challenge)].compactMap { $0 }.joined(separator: " · "))
                            .font(.subheadline).foregroundStyle(Palette.muted)
                        if challenge.target > 0 {
                            Text("Meta: \(Challenges.value(challenge.metric, challenge.target))")
                        }
                    }
                    HStack {
                        Text("Código: \(challenge.code)").font(.title3.monospaced().weight(.semibold)).foregroundStyle(Palette.green)
                        Spacer()
                        ShareLink(item: "Únete a mi reto \"\(challenge.title)\" en Gym Tracker con el código \(challenge.code)") {
                            Image(systemName: "square.and.arrow.up")
                        }
                        .accessibilityLabel("Compartir código")
                    }
                }
                Section {
                    ForEach(Array(members.enumerated()), id: \.element.id) { index, member in
                        HStack(spacing: 12) {
                            Text("\(index + 1)").font(.headline.monospacedDigit()).frame(width: 24)
                            AvatarView(user: member.user, size: 32)
                            Text(member.user?.displayName ?? "Alguien")
                                .fontWeight(member.id == memberId ? .bold : .regular)
                            Spacer()
                            VStack(alignment: .trailing, spacing: 2) {
                                Text(Challenges.value(challenge.metric, member.value)).font(.subheadline.monospacedDigit())
                                if challenge.target > 0 {
                                    ProgressView(value: min(1, member.value / challenge.target))
                                        .tint(Palette.green)
                                        .frame(width: 70)
                                }
                            }
                        }
                    }
                } header: {
                    SectionLabel("Tabla")
                }
                Section {
                    if isCreator {
                        Button("Eliminar reto", role: .destructive) { confirmDelete = true }.disabled(busy)
                    } else {
                        Button("Salir del reto", role: .destructive) { confirmLeave = true }.disabled(busy)
                    }
                }
            }
        }
        .overlay { if challenge == nil && error == nil { ProgressView() } }
        .refreshable { await load() }
        .task { if challenge == nil { await load() } }
        .navigationTitle("Reto")
        .navigationBarTitleDisplayMode(.inline)
        .alert("¿Salir del reto?", isPresented: $confirmLeave) {
            Button("Salir", role: .destructive) { Task { await leave() } }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("Tu avance se quita de la tabla. Puedes volver a unirte con el código.")
        }
        .alert("¿Eliminar el reto?", isPresented: $confirmDelete) {
            Button("Eliminar", role: .destructive) { Task { await deleteChallenge() } }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("Se borra para todas las personas que están en él.")
        }
    }

    private func load() async {
        do {
            challenge = try await SocialService.challenge(challengeId)
            members = try await SocialService.challengeMembers(challengeId)
            error = nil
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
    }

    private func leave() async {
        busy = true
        do {
            try await SocialService.leaveChallenge(memberId: memberId)
            onChanged()
            dismiss()
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
        busy = false
    }

    private func deleteChallenge() async {
        busy = true
        do {
            try await SocialService.deleteChallenge(challengeId)
            onChanged()
            dismiss()
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
        busy = false
    }
}
