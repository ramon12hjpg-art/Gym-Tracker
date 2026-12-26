import SwiftUI
import SwiftData

/// Rangos por músculo con mis entrenamientos de los últimos 90 días.
struct RanksView: View {
    @Query(sort: \BodyEntry.day, order: .reverse) private var entries: [BodyEntry]
    @Query(filter: #Predicate<Workout> { $0.finishedAt != nil }) private var workouts: [Workout]
    @AppStorage(RankProfile.sexKey) private var sex = ""
    @AppStorage(RankProfile.birthYearKey) private var birthYear = 0
    @AppStorage(RankProfile.shareKey) private var share = false
    @State private var account = AccountStore.shared
    @State private var shareMessage: String?

    private var currentYear: Int { Calendar(identifier: .gregorian).component(.year, from: .now) }

    var body: some View {
        let rankBody = RankProfile.body(entries: entries)
        let ranks = rankBody.map { MuscleRanks.compute(MuscleRanks.sets(from: workouts), body: $0) } ?? [:]
        List {
            Section {
                Picker("Sexo", selection: $sex) {
                    Text("Elegir").tag("")
                    Text("Hombre").tag("hombre")
                    Text("Mujer").tag("mujer")
                }
                Picker("Año de nacimiento", selection: $birthYear) {
                    Text("Sin dato").tag(0)
                    ForEach((1940...(currentYear - 12)).reversed(), id: \.self) { Text(String($0)).tag($0) }
                }
                if BodyStats.latest(entries, { $0.weightKg }) == nil || BodyStats.latest(entries, { $0.heightCm }) == nil {
                    NavigationLink("Registra tu peso y estatura en Cuerpo") { BodyView() }
                        .foregroundStyle(Palette.red)
                }
            } header: {
                SectionLabel("Tus datos")
            } footer: {
                Text("Se usan solo para calcular tus rangos y se quedan en este iPhone. Sin año de nacimiento no se ajusta por edad.")
            }

            if rankBody != nil {
                if !ranks.isEmpty {
                    Section {
                        RankMap(ranks: ranks.mapValues(\.rank))
                            .frame(maxHeight: 300)
                            .frame(maxWidth: .infinity)
                        HStack(spacing: 8) {
                            ForEach(Rank.allCases, id: \.self) { rank in
                                Circle().fill(rank.color).frame(width: 9, height: 9)
                                    .accessibilityLabel(rank.label)
                            }
                            Text("Bronce a Heroico").font(.caption).foregroundStyle(Palette.muted)
                        }
                    }
                }
                Section {
                    ForEach(MuscleRanks.groups, id: \.self) { group in
                        rankRow(group, ranks[group])
                    }
                } header: {
                    SectionLabel("Rangos")
                } footer: {
                    Text("Es una estimación con tus series de los últimos 90 días: máximo estimado (fórmula de Epley) en relación con tu peso, corregido por estatura, edad y sexo. No es una medición.")
                }
                if account.session != nil {
                    Section {
                        Toggle("Mostrar mis rangos en mi perfil", isOn: $share)
                            .onChange(of: share) { _, _ in Task { await syncShare(ranks) } }
                        if let shareMessage { Text(shareMessage).font(.footnote).foregroundStyle(Palette.muted) }
                    } footer: {
                        Text("Solo se sube el rango de cada músculo. Tu peso, estatura y edad nunca salen del iPhone.")
                    }
                }
            }
        }
        .navigationTitle("Rangos")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            if account.session != nil && share { await syncShare(ranks) }
        }
    }

    private func rankRow(_ group: String, _ rank: MuscleRank?) -> some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                Text(MuscleGroups.displayName(group)).font(.subheadline.weight(.semibold))
                if let rank {
                    Text("\(rank.exerciseName): \(rank.weightKg > 0 ? "\(Format.weight(rank.weightKg)) × " : "")\(rank.reps)")
                        .font(.caption).foregroundStyle(Palette.muted)
                    if let next = rank.rank.next, let weight = rank.nextWeightKg {
                        Text("\(next.label) con \(Format.weight(weight)) × \(rank.reps)")
                            .font(.caption).foregroundStyle(Palette.muted)
                    }
                } else {
                    Text("Sin series en 90 días").font(.caption).foregroundStyle(Palette.muted)
                }
            }
            Spacer()
            if let rank { RankBadge(rank: rank.rank) }
        }
        .accessibilityElement(children: .combine)
    }

    private func syncShare(_ ranks: [String: MuscleRank]) async {
        do {
            try await SocialService.setRanks(share ? MuscleRanks.shareable(ranks) : nil)
            shareMessage = share ? "Tus rangos se ven en tu perfil." : nil
        } catch {
            AccountStore.shared.handle(error)
            shareMessage = error.localizedDescription
        }
    }
}

struct RankBadge: View {
    let rank: Rank
    var body: some View {
        Text(rank.label)
            .font(.caption.weight(.bold))
            .foregroundStyle(Color.black)
            .padding(.horizontal, 10)
            .padding(.vertical, 4)
            .background(rank.color, in: Capsule())
    }
}

/// Mis rangos junto a los de otra persona (solo los que ella decidió mostrar).
struct CompareRanksView: View {
    let user: SocialUser
    @Query(sort: \BodyEntry.day, order: .reverse) private var entries: [BodyEntry]
    @Query(filter: #Predicate<Workout> { $0.finishedAt != nil }) private var workouts: [Workout]
    @State private var theirs: [String: Int]?
    @State private var error: String?

    var body: some View {
        let mine = RankProfile.body(entries: entries).map { MuscleRanks.compute(MuscleRanks.sets(from: workouts), body: $0) } ?? [:]
        List {
            if let error {
                Text(error).foregroundStyle(Palette.red)
            } else if let theirs, theirs.isEmpty {
                Text("\(user.displayName) no muestra sus rangos.").foregroundStyle(Palette.muted)
            } else if let theirs {
                Section {
                    HStack {
                        Text("Músculo").frame(maxWidth: .infinity, alignment: .leading)
                        Text("Tú").frame(width: 90)
                        Text("@\(user.username)").lineLimit(1).frame(width: 110)
                    }
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(Palette.muted)
                    ForEach(MuscleRanks.groups, id: \.self) { group in
                        HStack {
                            Text(MuscleGroups.displayName(group)).frame(maxWidth: .infinity, alignment: .leading)
                            cell(mine[group]?.rank).frame(width: 90)
                            cell(theirs[group].flatMap(Rank.init(rawValue:))).frame(width: 110)
                        }
                    }
                } footer: {
                    if mine.isEmpty {
                        Text("Para ver los tuyos, completa tus datos en Rangos.")
                    }
                }
            }
        }
        .overlay { if theirs == nil && error == nil { ProgressView() } }
        .task {
            do {
                theirs = try await SocialService.ranksOf(user.id)
            } catch {
                AccountStore.shared.handle(error)
                self.error = error.localizedDescription
            }
        }
        .navigationTitle("Comparar rangos")
        .navigationBarTitleDisplayMode(.inline)
    }

    @ViewBuilder private func cell(_ rank: Rank?) -> some View {
        if let rank { RankBadge(rank: rank) } else { Text("—").foregroundStyle(Palette.muted) }
    }
}
