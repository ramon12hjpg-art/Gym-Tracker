import SwiftUI
import PhotosUI

/// Perfil de una persona (o el mío): foto, nombre, bio, seguidores y sus publicaciones.
struct ProfileView: View {
    let userId: String
    @State private var profile: SocialProfile?
    @State private var posts: [FeedPost] = []
    @State private var error: String?
    @State private var busy = false
    @State private var editingBio = false
    @State private var avatarItem: PhotosPickerItem?
    @State private var avatarMenu = false
    @State private var pickingAvatar = false
    @State private var showAccount = false
    @State private var openPost: FeedPost?
    @State private var routines: [PublishedRoutine] = []
    @State private var publishing = false
    @State private var comparingRanks = false

    var body: some View {
        List {
            if let error {
                Section {
                    Text(error).foregroundStyle(Palette.red)
                    Button("Reintentar") { Task { await load() } }
                }
            }
            if let profile {
                Section { header(profile) }
                    .listRowSeparator(.hidden)
                Section {
                    if routines.isEmpty {
                        Text(profile.isMe ? "Publica tu rutina para que otros la copien." : "Aún no ha publicado rutinas.")
                            .foregroundStyle(Palette.muted)
                    }
                    ForEach(routines) { routine in
                        NavigationLink {
                            PublishedRoutineDetailView(routineId: routine.id) { Task { await load() } }
                        } label: {
                            PublishedRoutineRow(routine: routine, showAuthor: false)
                        }
                    }
                } header: {
                    HStack {
                        SectionLabel("Rutinas")
                        Spacer()
                        if profile.isMe {
                            Button("Publicar") { publishing = true }
                                .font(.subheadline)
                                .textCase(nil)
                        }
                    }
                }
                Section {
                    if posts.isEmpty {
                        Text(profile.isMe ? "Aún no has publicado nada." : "Aún no ha publicado nada.")
                            .foregroundStyle(Palette.muted)
                    }
                    ForEach($posts) { $post in
                        PostRow(post: $post, onDeleted: { posts.removeAll { $0.id == post.id } }, onOpenComments: { openPost = post })
                    }
                } header: {
                    SectionLabel("Publicaciones")
                }
            }
        }
        .listStyle(.plain)
        .overlay { if profile == nil && error == nil { ProgressView() } }
        .refreshable { await load() }
        .task { if profile == nil { await load() } }
        .navigationTitle(profile.map { "@\($0.user.username)" } ?? "Perfil")
        .navigationBarTitleDisplayMode(.inline)
        .navigationDestination(isPresented: $showAccount) { AccountView() }
        .navigationDestination(isPresented: $comparingRanks) {
            if let profile { CompareRanksView(user: profile.user) }
        }
        .navigationDestination(item: $openPost) { selected in
            PostDetailView(post: selected) { count in
                if let index = posts.firstIndex(where: { $0.id == selected.id }) { posts[index].comments = count }
            }
        }
        .sheet(isPresented: $publishing) {
            NavigationStack { PublishRoutineView { Task { await load() } } }
        }
        .sheet(isPresented: $editingBio) {
            NavigationStack {
                EditBioView(initial: profile?.user.bio ?? "") { Task { await load() } }
            }
        }
        .confirmationDialog("Foto de perfil", isPresented: $avatarMenu, titleVisibility: .visible) {
            Button("Elegir foto") { pickingAvatar = true }
            if !(profile?.user.avatarURL.isEmpty ?? true) {
                Button("Quitar foto", role: .destructive) { Task { await removeAvatar() } }
            }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("La ven las personas con cuenta en tu perfil y tus publicaciones.")
        }
        .photosPicker(isPresented: $pickingAvatar, selection: $avatarItem, matching: .images)
        .onChange(of: avatarItem) { _, new in
            guard let new else { return }
            Task { await uploadAvatar(new) }
        }
    }

    @ViewBuilder
    private func header(_ profile: SocialProfile) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 16) {
                if profile.isMe {
                    Button { avatarMenu = true } label: {
                        AvatarView(user: profile.user, size: 72)
                            .overlay(alignment: .bottomTrailing) {
                                Image(systemName: "camera.fill")
                                    .font(.caption2)
                                    .padding(5)
                                    .background(Palette.surfaceHighest, in: Circle())
                            }
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Cambiar foto de perfil")
                } else {
                    AvatarView(user: profile.user, size: 72)
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(profile.user.displayName).font(.title3.bold())
                    Text("@\(profile.user.username)").font(.subheadline).foregroundStyle(Palette.muted)
                }
            }
            if !profile.user.bio.isEmpty { Text(profile.user.bio) }
            HStack(spacing: 28) {
                count(profile.followers, profile.followers == 1 ? "seguidor" : "seguidores")
                count(profile.following, "siguiendo")
                count(posts.count, posts.count == 1 ? "publicación" : "publicaciones")
            }
            if profile.isMe {
                HStack {
                    Button("Editar perfil") { editingBio = true }
                        .buttonStyle(.bordered)
                        .frame(maxWidth: .infinity)
                    Button("Cuenta") { showAccount = true }
                        .buttonStyle(.bordered)
                        .frame(maxWidth: .infinity)
                }
            } else {
                HStack {
                    if profile.myFollowId == nil {
                        Button { Task { await toggleFollow() } } label: {
                            Text("Seguir").frame(maxWidth: .infinity, minHeight: 36)
                        }
                        .buttonStyle(.borderedProminent)
                        .foregroundStyle(Color.black)
                        .disabled(busy)
                    } else {
                        Button { Task { await toggleFollow() } } label: {
                            Text("Siguiendo").frame(maxWidth: .infinity, minHeight: 36)
                        }
                        .buttonStyle(.bordered)
                        .disabled(busy)
                    }
                    Button { comparingRanks = true } label: {
                        Text("Comparar rangos").frame(maxWidth: .infinity, minHeight: 36)
                    }
                    .buttonStyle(.bordered)
                }
            }
        }
        .padding(.vertical, 8)
    }

    private func count(_ value: Int, _ label: String) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("\(value)").font(.headline.monospacedDigit())
            Text(label).font(.caption).foregroundStyle(Palette.muted)
        }
    }

    private func load() async {
        do {
            profile = try await SocialService.profile(userId)
            posts = try await SocialService.postsBy(userId)
            routines = try await SocialService.routinesBy(userId)
            error = nil
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
    }

    private func toggleFollow() async {
        guard var current = profile else { return }
        busy = true
        do {
            if let followId = current.myFollowId {
                try await SocialService.unfollow(followId)
                current.myFollowId = nil
                current.followers = max(0, current.followers - 1)
            } else {
                current.myFollowId = try await SocialService.follow(current.user.id)
                current.followers += 1
            }
            profile = current
            error = nil
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
        busy = false
    }

    private func uploadAvatar(_ item: PhotosPickerItem) async {
        defer { avatarItem = nil }
        guard let data = try? await item.loadTransferable(type: Data.self), let image = UIImage(data: data),
              let jpeg = ImageShrink.avatar(image) else {
            error = "No se pudo leer la foto"
            return
        }
        do {
            try await SocialService.uploadAvatar(jpeg)
            await load()
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
    }

    private func removeAvatar() async {
        do {
            try await SocialService.removeAvatar()
            await load()
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
    }
}

struct EditBioView: View {
    let initial: String
    var onSaved: () -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var bio = ""
    @State private var busy = false
    @State private var error: String?

    var body: some View {
        Form {
            Section {
                TextField("Ej. Entreno 4 días, enfocado en fuerza", text: $bio, axis: .vertical)
                    .lineLimit(3...6)
                    .onChange(of: bio) { _, new in
                        if new.count > SocialRules.bioMax { bio = String(new.prefix(SocialRules.bioMax)) }
                    }
            } header: {
                Text("Sobre ti")
            } footer: {
                Text("\(bio.count)/\(SocialRules.bioMax)")
            }
            if let error {
                Section { Text(error).foregroundStyle(Palette.red) }
            }
        }
        .navigationTitle("Editar perfil")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { bio = initial }
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) {
                if busy {
                    ProgressView()
                } else {
                    Button("Guardar") { Task { await save() } }
                }
            }
        }
    }

    private func save() async {
        busy = true
        do {
            try await SocialService.updateBio(bio)
            onSaved()
            dismiss()
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
        busy = false
    }
}

/// Buscar personas por @usuario o nombre.
struct SearchUsersView: View {
    @State private var query = ""
    @State private var results: [SocialUser] = []
    @State private var error: String?
    @State private var searched = false

    var body: some View {
        List {
            if let error {
                Text(error).foregroundStyle(Palette.red)
            } else if SocialRules.filterText(query).count < 2 {
                Text("Escribe al menos 2 letras del @usuario o del nombre.")
                    .foregroundStyle(Palette.muted)
            } else if searched && results.isEmpty {
                Text("No encontramos a nadie con \"\(query)\".")
                    .foregroundStyle(Palette.muted)
            }
            ForEach(results) { user in
                NavigationLink(value: user) {
                    HStack(spacing: 12) {
                        AvatarView(user: user)
                        VStack(alignment: .leading, spacing: 1) {
                            Text(user.displayName).font(.subheadline.weight(.semibold))
                            Text("@\(user.username)").font(.caption).foregroundStyle(Palette.muted)
                        }
                    }
                }
            }
        }
        .listStyle(.plain)
        .navigationTitle("Buscar personas")
        .navigationBarTitleDisplayMode(.inline)
        .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always), prompt: "@usuario o nombre")
        .textInputAutocapitalization(.never)
        .autocorrectionDisabled()
        .task(id: query) {
            searched = false
            guard SocialRules.filterText(query).count >= 2 else {
                results = []
                error = nil
                return
            }
            try? await Task.sleep(for: .milliseconds(400))
            if Task.isCancelled { return }
            do {
                results = try await SocialService.searchUsers(query)
                error = nil
            } catch {
                AccountStore.shared.handle(error)
                self.error = error.localizedDescription
            }
            searched = true
        }
    }
}
