import SwiftUI
import PhotosUI

/// Feed: publicaciones mías y de la gente que sigo.
struct FeedView: View {
    @State private var posts: [FeedPost] = []
    @State private var loaded = false
    @State private var error: String?
    @State private var composing = false
    @State private var searching = false
    @State private var openUser: SocialUser?
    @State private var openPost: FeedPost?
    @State private var unread = 0

    var body: some View {
        List {
            if let error {
                Section {
                    Text(error).foregroundStyle(Palette.red)
                    Button("Reintentar") { Task { await load() } }
                }
            }
            NavigationLink {
                PopularRoutinesView()
            } label: {
                Label("Rutinas de la comunidad", systemImage: "list.bullet.rectangle")
            }
            NavigationLink {
                ChallengesView()
            } label: {
                Label("Retos", systemImage: "flag.checkered")
            }
            if loaded && posts.isEmpty && error == nil {
                emptyState
                    .listRowBackground(Color.clear)
            }
            ForEach($posts) { $post in
                PostRow(post: $post, onDeleted: { posts.removeAll { $0.id == post.id } }, onOpenAuthor: { openUser = $0 }, onOpenComments: { openPost = post })
            }
        }
        .listStyle(.plain)
        .overlay { if !loaded && error == nil { ProgressView() } }
        .refreshable { await load() }
        .task { if !loaded { await load() } }
        .navigationTitle("Feed")
        .toolbar {
            ToolbarItem(placement: .topBarLeading) {
                if let session = AccountStore.shared.session {
                    NavigationLink(value: SocialUser(id: session.userId, username: session.username, name: session.name, bio: "", avatarURL: "")) {
                        Image(systemName: "person.crop.circle")
                    }
                    .accessibilityLabel("Mi perfil")
                }
            }
            ToolbarItemGroup(placement: .topBarTrailing) {
                NavigationLink {
                    NoticesView().onDisappear { unread = 0 }
                } label: {
                    Image(systemName: unread > 0 ? "bell.badge.fill" : "bell")
                }
                .accessibilityLabel(unread > 0 ? "Avisos, \(unread) nuevos" : "Avisos")
                Button { searching = true } label: { Image(systemName: "magnifyingglass") }
                    .accessibilityLabel("Buscar personas")
                Button { composing = true } label: { Image(systemName: "square.and.pencil") }
                    .accessibilityLabel("Publicar algo")
            }
        }
        .navigationDestination(isPresented: $searching) { SearchUsersView() }
        .navigationDestination(item: $openUser) { ProfileView(userId: $0.id) }
        .navigationDestination(item: $openPost) { selected in
            PostDetailView(post: selected) { count in
                if let index = posts.firstIndex(where: { $0.id == selected.id }) { posts[index].comments = count }
            }
            .onDisappear { Task { await countUnread() } }
        }
        .sheet(isPresented: $composing) {
            NavigationStack { NewPostView { Task { await load() } } }
        }
    }

    private var emptyState: some View {
        VStack(spacing: 12) {
            Image(systemName: "person.2")
                .font(.system(size: 40))
                .foregroundStyle(Palette.muted)
            Text("Tu Feed está vacío").font(.headline)
            Text("Sigue a tus amigos para ver sus entrenamientos, o publica algo tú.")
                .font(.subheadline)
                .foregroundStyle(Palette.muted)
                .multilineTextAlignment(.center)
            HStack {
                Button("Buscar personas") { searching = true }
                    .buttonStyle(.borderedProminent)
                    .foregroundStyle(Color.black)
                Button("Publicar algo") { composing = true }
                    .buttonStyle(.bordered)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 40)
    }

    /// Avisos más nuevos que el último visto. Si falla, no se muestra nada (el Feed ya cargó).
    private func countUnread() async {
        guard let notices = try? await SocialService.notices() else { return }
        let seen = NoticesSeen.value
        unread = notices.filter { $0.created > seen }.count
    }

    private func load() async {
        do {
            let following = try await SocialService.followingUsers()
            posts = try await SocialService.feedPosts(following: following)
            error = nil
            await countUnread()
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
        loaded = true
    }
}

/// Foto de perfil redonda, o la inicial si no tiene.
struct AvatarView: View {
    let user: SocialUser?
    var size: CGFloat = 40

    var body: some View {
        Group {
            if let user, let url = URL(string: user.avatarURL), !user.avatarURL.isEmpty {
                AsyncImage(url: url) { phase in
                    if let image = phase.image {
                        image.resizable().scaledToFill()
                    } else {
                        initial
                    }
                }
            } else {
                initial
            }
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
        .accessibilityHidden(true)
    }

    private var initial: some View {
        ZStack {
            Palette.surfaceHighest
            Text(String((user?.displayName ?? "?").replacingOccurrences(of: "@", with: "").prefix(1)).uppercased())
                .font(.system(size: size * 0.42, weight: .semibold))
                .foregroundStyle(Palette.green)
        }
    }
}

struct PostRow: View {
    @Binding var post: FeedPost
    var onDeleted: () -> Void
    /// nil cuando ya estoy en el perfil del autor.
    var onOpenAuthor: ((SocialUser) -> Void)? = nil
    /// nil cuando ya estoy en el detalle de la publicación.
    var onOpenComments: (() -> Void)? = nil
    @State private var busy = false
    @State private var confirmDelete = false
    @State private var error: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            header
            if post.isWorkout {
                if let summary = post.summary { WorkoutSummaryView(summary: summary) }
                if !post.note.isEmpty { Text(post.note) }
            } else {
                if !post.text.isEmpty { Text(post.text) }
                if let url = URL(string: post.imageURL), !post.imageURL.isEmpty {
                    AsyncImage(url: url) { phase in
                        if let image = phase.image {
                            image.resizable().scaledToFit()
                        } else if phase.error != nil {
                            Label("No se pudo cargar la foto", systemImage: "photo")
                                .font(.footnote)
                                .foregroundStyle(Palette.muted)
                        } else {
                            Palette.surfaceHigh.frame(height: 220)
                        }
                    }
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                }
            }
            HStack(spacing: 20) {
                Button {
                    Task { await toggleLike() }
                } label: {
                    Label("\(post.likes)", systemImage: post.myLikeId == nil ? "heart" : "heart.fill")
                        .foregroundStyle(post.myLikeId == nil ? Palette.muted : Palette.red)
                }
                .buttonStyle(.borderless)
                .disabled(busy)
                .accessibilityLabel(post.myLikeId == nil ? "Me gusta, \(post.likes)" : "Quitar me gusta, \(post.likes)")
                Button {
                    onOpenComments?()
                } label: {
                    Label("\(post.comments)", systemImage: "bubble.right")
                        .foregroundStyle(Palette.muted)
                }
                .buttonStyle(.borderless)
                .disabled(onOpenComments == nil)
                .accessibilityLabel("\(post.comments) comentarios")
                Spacer()
            }
            .font(.subheadline)
            if let error { Text(error).font(.caption).foregroundStyle(Palette.red) }
        }
        .padding(.vertical, 6)
        .alert("¿Borrar la publicación?", isPresented: $confirmDelete) {
            Button("Borrar", role: .destructive) { Task { await delete() } }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("Se borra del servidor para todos.")
        }
    }

    private var header: some View {
        HStack(spacing: 10) {
            if let author = post.author {
                Button {
                    onOpenAuthor?(author)
                } label: {
                    HStack(spacing: 10) {
                        AvatarView(user: author)
                        VStack(alignment: .leading, spacing: 1) {
                            Text(author.displayName).font(.subheadline.weight(.semibold))
                            Text("@\(author.username) · \(SocialRules.relative(post.created))")
                                .font(.caption)
                                .foregroundStyle(Palette.muted)
                        }
                    }
                }
                .buttonStyle(.borderless)
                .foregroundStyle(.primary)
                .disabled(onOpenAuthor == nil)
            }
            Spacer()
            if post.isMine {
                Menu {
                    Button("Borrar publicación", systemImage: "trash", role: .destructive) { confirmDelete = true }
                } label: {
                    Image(systemName: "ellipsis")
                        .frame(width: 44, height: 44)
                }
                .accessibilityLabel("Opciones de la publicación")
            }
        }
    }

    private func toggleLike() async {
        busy = true
        do {
            post = try await SocialService.toggleLike(post)
            error = nil
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
        busy = false
    }

    private func delete() async {
        do {
            try await SocialService.deletePost(post.id)
            onDeleted()
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
    }
}

/// Resumen de un entrenamiento compartido: lo mismo que muestra Android.
struct WorkoutSummaryView: View {
    let summary: PostSummary

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 6) {
                Image(systemName: "dumbbell.fill").foregroundStyle(Palette.green)
                Text(title).font(.subheadline.weight(.semibold))
            }
            HStack(spacing: 18) {
                stat("\(summary.exerciseCount)", "ejercicios")
                stat("\(summary.workingSets)", "series")
                stat("\(Format.weight(summary.volumeKg))", "volumen")
                if let minutes = summary.durationMinutes { stat("\(minutes) min", "duración") }
            }
            ForEach(Array(summary.exercises.enumerated()), id: \.offset) { _, exercise in
                HStack {
                    Text(exercise.name).font(.footnote).lineLimit(1)
                    Spacer()
                    Text(best(exercise)).font(.footnote.monospacedDigit()).foregroundStyle(Palette.muted)
                }
            }
            if summary.exerciseCount > summary.exercises.count {
                Text("y \(summary.exerciseCount - summary.exercises.count) más")
                    .font(.caption)
                    .foregroundStyle(Palette.muted)
            }
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Palette.surfaceHigh, in: RoundedRectangle(cornerRadius: 12))
    }

    private var title: String {
        let groups = summary.groups.prefix(3).map(MuscleGroups.displayName).joined(separator: ", ")
        return groups.isEmpty ? "Entrenamiento" : "Entrenamiento de \(groups)"
    }

    private func stat(_ value: String, _ label: String) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(value).font(.subheadline.weight(.bold).monospacedDigit())
            Text(label).font(.caption2).foregroundStyle(Palette.muted)
        }
    }

    private func best(_ exercise: PostExercise) -> String {
        if exercise.isTime { return "\(exercise.bestReps) s" }
        if exercise.bestKg > 0 { return "\(Format.weight(exercise.bestKg)) × \(exercise.bestReps)" }
        return exercise.bestReps > 0 ? "\(exercise.bestReps) reps" : ""
    }
}

/// Publicación normal: texto y una foto opcional.
struct NewPostView: View {
    var onPosted: () -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var text = ""
    @State private var item: PhotosPickerItem?
    @State private var image: UIImage?
    @State private var busy = false
    @State private var error: String?

    private var canPost: Bool { !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || image != nil }

    var body: some View {
        Form {
            Section {
                TextField("¿Qué quieres compartir?", text: $text, axis: .vertical)
                    .lineLimit(4...10)
                    .onChange(of: text) { _, new in
                        if new.count > SocialRules.postTextMax { text = String(new.prefix(SocialRules.postTextMax)) }
                    }
            } footer: {
                Text("\(text.count)/\(SocialRules.postTextMax)")
            }
            Section {
                if let image {
                    Image(uiImage: image)
                        .resizable()
                        .scaledToFit()
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                    Button("Quitar foto", role: .destructive) {
                        self.image = nil
                        item = nil
                    }
                }
                PhotosPicker(selection: $item, matching: .images) {
                    Label(image == nil ? "Agregar foto" : "Cambiar foto", systemImage: "photo")
                }
            }
            if let error {
                Section { Text(error).foregroundStyle(Palette.red) }
            }
        }
        .navigationTitle("Nueva publicación")
        .navigationBarTitleDisplayMode(.inline)
        .onChange(of: item) { _, new in
            Task {
                if let data = try? await new?.loadTransferable(type: Data.self), let picked = UIImage(data: data) {
                    image = picked
                }
            }
        }
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) {
                if busy {
                    ProgressView()
                } else {
                    Button("Publicar") { Task { await post() } }.disabled(!canPost)
                }
            }
        }
    }

    private func post() async {
        busy = true
        error = nil
        do {
            let jpeg = image.flatMap(ImageShrink.post)
            try await SocialService.createPost(text: text, jpeg: jpeg)
            onPosted()
            dismiss()
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
        busy = false
    }
}
