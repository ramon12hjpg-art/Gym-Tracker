import SwiftUI

/// Publicación con sus comentarios. Se abre desde el Feed, un perfil o un aviso.
struct PostDetailView: View {
    let postId: String
    /// Avisa el nuevo número de comentarios para actualizar la lista de donde vino.
    var onCommentsChanged: ((Int) -> Void)? = nil
    @State private var post: FeedPost?
    @State private var comments: [PostComment] = []
    @State private var text = ""
    @State private var loaded = false
    @State private var busy = false
    @State private var error: String?
    @State private var gone = false
    @State private var openUser: SocialUser?
    @State private var pendingDelete: PostComment?
    @Environment(\.dismiss) private var dismiss

    init(post: FeedPost, onCommentsChanged: ((Int) -> Void)? = nil) {
        postId = post.id
        self.onCommentsChanged = onCommentsChanged
        _post = State(initialValue: post)
    }

    init(postId: String) {
        self.postId = postId
    }

    var body: some View {
        List {
            if gone {
                Text("Esta publicación ya no existe.").foregroundStyle(Palette.muted)
            }
            if let error {
                Section {
                    Text(error).foregroundStyle(Palette.red)
                    Button("Reintentar") { Task { await load() } }
                }
            }
            if post != nil {
                Section {
                    PostRow(post: Binding(get: { post! }, set: { post = $0 }),
                            onDeleted: { dismiss() }, onOpenAuthor: { openUser = $0 })
                }
                Section {
                    if loaded && comments.isEmpty {
                        Text("Aún no hay comentarios. Escribe el primero.").foregroundStyle(Palette.muted)
                    }
                    ForEach(comments) { comment in
                        commentRow(comment)
                    }
                } header: {
                    SectionLabel("Comentarios")
                }
            }
        }
        .listStyle(.plain)
        .overlay { if post == nil && !gone && error == nil { ProgressView() } }
        .refreshable { await load() }
        .task { if !loaded { await load() } }
        .navigationTitle("Publicación")
        .navigationBarTitleDisplayMode(.inline)
        .navigationDestination(item: $openUser) { ProfileView(userId: $0.id) }
        .safeAreaInset(edge: .bottom) { if post != nil { composer } }
        .confirmationDialog("¿Borrar el comentario?", isPresented: Binding(get: { pendingDelete != nil }, set: { if !$0 { pendingDelete = nil } }),
                            titleVisibility: .visible) {
            Button("Borrar", role: .destructive) {
                if let comment = pendingDelete { Task { await delete(comment) } }
            }
            Button("Cancelar", role: .cancel) {}
        }
    }

    private func commentRow(_ comment: PostComment) -> some View {
        HStack(alignment: .top, spacing: 10) {
            Button {
                if let user = comment.user { openUser = user }
            } label: {
                AvatarView(user: comment.user, size: 32)
            }
            .buttonStyle(.borderless)
            .accessibilityLabel("Ver perfil de \(comment.user?.displayName ?? "esta persona")")
            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 6) {
                    Text(comment.user?.displayName ?? "Alguien").font(.subheadline.weight(.semibold))
                    Text(SocialRules.relative(comment.created)).font(.caption).foregroundStyle(Palette.muted)
                }
                Text(comment.text).font(.subheadline)
            }
            Spacer(minLength: 0)
            if comment.canDelete {
                Button {
                    pendingDelete = comment
                } label: {
                    Image(systemName: "trash").font(.caption).foregroundStyle(Palette.muted).frame(width: 36, height: 36)
                }
                .buttonStyle(.borderless)
                .accessibilityLabel("Borrar comentario")
            }
        }
    }

    private var composer: some View {
        HStack(spacing: 8) {
            TextField("Escribe un comentario", text: $text, axis: .vertical)
                .lineLimit(1...4)
                .textFieldStyle(.roundedBorder)
                .onChange(of: text) { _, new in
                    if new.count > SocialRules.commentMax { text = String(new.prefix(SocialRules.commentMax)) }
                }
            Button {
                Task { await send() }
            } label: {
                if busy { ProgressView() } else { Image(systemName: "paperplane.fill") }
            }
            .frame(width: 44, height: 44)
            .disabled(busy || text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            .accessibilityLabel("Enviar comentario")
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(.bar)
    }

    private func load() async {
        do {
            guard let fresh = try await SocialService.post(postId) else {
                gone = true
                post = nil
                loaded = true
                return
            }
            post = fresh
            comments = try await SocialService.comments(fresh)
            post?.comments = comments.count
            onCommentsChanged?(comments.count)
            error = nil
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
        loaded = true
    }

    private func send() async {
        guard let post else { return }
        busy = true
        do {
            try await SocialService.addComment(postId: post.id, text: text)
            text = ""
            Keyboard.hide()
            await load()
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
        busy = false
    }

    private func delete(_ comment: PostComment) async {
        do {
            try await SocialService.deleteComment(comment.id)
            await load()
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
        pendingDelete = nil
    }
}

/// Quién me siguió, me dio me gusta o comentó.
struct NoticesView: View {
    @State private var notices: [Notice] = []
    @State private var seenBefore = NoticesSeen.value
    @State private var loaded = false
    @State private var error: String?
    @State private var openUser: SocialUser?
    @State private var openPostId: String?

    var body: some View {
        List {
            if let error {
                Section {
                    Text(error).foregroundStyle(Palette.red)
                    Button("Reintentar") { Task { await load() } }
                }
            }
            if loaded && error == nil && notices.isEmpty {
                Text("Aquí verás cuando alguien te siga, le dé me gusta a tus publicaciones o las comente.")
                    .foregroundStyle(Palette.muted)
            }
            ForEach(notices) { notice in
                Button {
                    if notice.type == .follow {
                        openUser = notice.user
                    } else {
                        openPostId = notice.postId
                    }
                } label: {
                    row(notice)
                }
                .foregroundStyle(.primary)
            }
        }
        .listStyle(.plain)
        .overlay { if !loaded && error == nil { ProgressView() } }
        .refreshable { await load() }
        .task { if !loaded { await load() } }
        .navigationTitle("Avisos")
        .navigationBarTitleDisplayMode(.inline)
        .navigationDestination(item: $openUser) { ProfileView(userId: $0.id) }
        .navigationDestination(isPresented: Binding(get: { openPostId != nil }, set: { if !$0 { openPostId = nil } })) {
            if let id = openPostId { PostDetailView(postId: id) }
        }
    }

    private func row(_ notice: Notice) -> some View {
        let who = notice.user?.displayName ?? "Alguien"
        let what: String
        switch notice.type {
        case .follow: what = "empezó a seguirte"
        case .like: what = "le dio me gusta a tu publicación"
        case .comment: what = "comentó: \(notice.text)"
        }
        return HStack(spacing: 12) {
            AvatarView(user: notice.user, size: 36)
            VStack(alignment: .leading, spacing: 2) {
                Text("\(who) \(what)").font(.subheadline).lineLimit(3)
                Text(SocialRules.relative(notice.created)).font(.caption).foregroundStyle(Palette.muted)
            }
            Spacer(minLength: 0)
            if notice.created > seenBefore {
                Text("Nuevo").font(.caption.weight(.semibold)).foregroundStyle(Palette.green)
            }
        }
        .contentShape(Rectangle())
    }

    private func load() async {
        do {
            notices = try await SocialService.notices()
            if let newest = notices.first?.created { NoticesSeen.mark(newest) }
            error = nil
        } catch {
            AccountStore.shared.handle(error)
            self.error = error.localizedDescription
        }
        loaded = true
    }
}
