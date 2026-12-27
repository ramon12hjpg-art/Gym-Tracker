import SwiftUI

/// Pestaña Comunidad: sin sesión explica qué es y ofrece entrar; con sesión muestra el Feed.
struct CommunityView: View {
    @State private var account = AccountStore.shared
    @State private var sheet: AuthSheet?
    @State private var pendingGoogle: PendingGoogleAccount?

    enum AuthSheet: String, Identifiable {
        case login, register
        var id: String { rawValue }
    }

    var body: some View {
        NavigationStack {
            Group {
                if account.session != nil {
                    FeedView()
                } else {
                    signedOut
                }
            }
            .navigationDestination(for: SocialUser.self) { ProfileView(userId: $0.id) }
        }
        .task { await account.refresh() }
        .sheet(item: $sheet) { which in
            NavigationStack {
                switch which {
                case .login: SignInView(onRegister: { sheet = .register }, onGooglePending: { pending in
                    sheet = nil
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { pendingGoogle = pending }
                })
                case .register: RegisterView()
                }
            }
        }
        .sheet(item: $pendingGoogle) { pending in
            NavigationStack { GoogleUsernameView(pending: pending) }
        }
    }

    private var signedOut: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Image(systemName: "person.2.fill")
                    .font(.system(size: 44))
                    .foregroundStyle(Palette.green)
                    .padding(.top, 24)
                Text("Comunidad")
                    .font(.largeTitle.bold())
                Text("Sigue a tus amigos, mira sus entrenamientos y comparte los tuyos. Es la misma comunidad que la app de Android.")
                    .foregroundStyle(Palette.muted)
                Text("La cuenta es opcional: tu rutina y tu historial siguen guardados en este iPhone aunque no la uses.")
                    .font(.footnote)
                    .foregroundStyle(Palette.muted)
                if GoogleAuth.available {
                    GoogleSignInButton { pendingGoogle = $0 }
                        .padding(.top, 8)
                }
                PrimaryButton(title: "Iniciar sesión", systemImage: "person.crop.circle") { sheet = .login }
                    .padding(.top, GoogleAuth.available ? 0 : 8)
                Button("Crear cuenta") { sheet = .register }
                    .frame(maxWidth: .infinity, minHeight: 44)
            }
            .padding(20)
        }
        .background(Palette.background)
        .toolbar(.hidden, for: .navigationBar)
    }
}

struct SignInView: View {
    var onRegister: () -> Void
    var onGooglePending: (PendingGoogleAccount) -> Void = { _ in }
    @Environment(\.dismiss) private var dismiss
    @State private var identity = ""
    @State private var password = ""
    @State private var busy = false
    @State private var error: String?

    var body: some View {
        Form {
            Section {
                TextField("Correo o @usuario", text: $identity)
                    .textContentType(.username)
                    .keyboardType(.emailAddress)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                SecureField("Contraseña", text: $password)
                    .textContentType(.password)
            } footer: {
                if let error { Text(error).foregroundStyle(Palette.red) }
            }
            Section {
                Button {
                    Task { await submit() }
                } label: {
                    HStack {
                        Text("Iniciar sesión")
                        if busy { Spacer(); ProgressView() }
                    }
                }
                .disabled(busy || identity.trimmingCharacters(in: .whitespaces).isEmpty || password.isEmpty)
            }
            if GoogleAuth.available {
                Section {
                    GoogleSignInButton(onPending: onGooglePending, onSignedIn: { dismiss() })
                        .listRowInsets(EdgeInsets())
                        .listRowBackground(Color.clear)
                }
            }
            Section {
                Button("No tengo cuenta: crear una", action: onRegister)
            }
        }
        .navigationTitle("Iniciar sesión")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } } }
    }

    private func submit() async {
        busy = true
        error = nil
        do {
            try await AccountStore.shared.login(identity: identity, password: password)
            dismiss()
        } catch {
            self.error = error.localizedDescription
        }
        busy = false
    }
}

struct RegisterView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var email = ""
    @State private var username = ""
    @State private var name = ""
    @State private var password = ""
    @State private var busy = false
    @State private var error: String?
    @State private var tried = false

    private var emailError: String? { AccountRules.emailError(email) }
    private var usernameError: String? { AccountRules.usernameError(AccountRules.normalizeUsername(username)) }
    private var passwordError: String? { AccountRules.passwordError(password) }
    private var nameError: String? { name.count > AccountRules.nameMax ? "Máximo \(AccountRules.nameMax) caracteres" : nil }
    private var valid: Bool { emailError == nil && usernameError == nil && passwordError == nil && nameError == nil }

    var body: some View {
        Form {
            Section {
                field("Correo", text: $email, error: emailError, keyboard: .emailAddress)
                field("@usuario", text: $username, error: usernameError, keyboard: .asciiCapable)
                VStack(alignment: .leading, spacing: 4) {
                    TextField("Nombre (opcional)", text: $name)
                    if let nameError { Text(nameError).font(.caption).foregroundStyle(Palette.red) }
                }
                VStack(alignment: .leading, spacing: 4) {
                    SecureField("Contraseña", text: $password)
                        .textContentType(.newPassword)
                    if tried, let passwordError { Text(passwordError).font(.caption).foregroundStyle(Palette.red) }
                }
            } footer: {
                VStack(alignment: .leading, spacing: 6) {
                    Text("Tu @usuario y tu nombre los ven las demás personas. Tu correo no.")
                    if let error { Text(error).foregroundStyle(Palette.red) }
                }
            }
            Section {
                Button {
                    tried = true
                    if valid { Task { await submit() } }
                } label: {
                    HStack {
                        Text("Crear cuenta")
                        if busy { Spacer(); ProgressView() }
                    }
                }
                .disabled(busy)
            }
        }
        .navigationTitle("Crear cuenta")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } } }
    }

    private func field(_ title: String, text: Binding<String>, error: String?, keyboard: UIKeyboardType) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            TextField(title, text: text)
                .keyboardType(keyboard)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
            if tried, let error { Text(error).font(.caption).foregroundStyle(Palette.red) }
        }
    }

    private func submit() async {
        busy = true
        error = nil
        do {
            try await AccountStore.shared.register(email: email, password: password, username: username, name: name)
            dismiss()
        } catch {
            self.error = error.localizedDescription
        }
        busy = false
    }
}

/// Datos de la cuenta: cambiar @usuario y nombre, cerrar sesión o borrar la cuenta.
struct AccountView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var account = AccountStore.shared
    @State private var username = ""
    @State private var name = ""
    @State private var busy = false
    @State private var message: String?
    @State private var confirmDelete = false

    private var usernameError: String? { AccountRules.usernameError(AccountRules.normalizeUsername(username)) }
    private var changed: Bool {
        guard let session = account.session else { return false }
        return AccountRules.normalizeUsername(username) != session.username || name.trimmingCharacters(in: .whitespaces) != session.name
    }

    var body: some View {
        Form {
            if let session = account.session {
                Section {
                    LabeledContent("Correo", value: session.email.isEmpty ? "—" : session.email)
                } footer: {
                    Text("Solo tú ves tu correo.")
                }
                Section("Perfil") {
                    VStack(alignment: .leading, spacing: 4) {
                        TextField("@usuario", text: $username)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                        if let usernameError { Text(usernameError).font(.caption).foregroundStyle(Palette.red) }
                    }
                    TextField("Nombre", text: $name)
                    Button {
                        Task { await save() }
                    } label: {
                        HStack {
                            Text("Guardar cambios")
                            if busy { Spacer(); ProgressView() }
                        }
                    }
                    .disabled(!changed || usernameError != nil || name.count > AccountRules.nameMax || busy)
                }
                if let message {
                    Section { Text(message).foregroundStyle(Palette.muted) }
                }
                Section {
                    Button("Cerrar sesión") {
                        account.logout()
                        dismiss()
                    }
                } footer: {
                    Text("Solo cierra la sesión en este iPhone. Tus entrenamientos se quedan aquí.")
                }
                Section {
                    Button("Borrar cuenta", role: .destructive) { confirmDelete = true }
                        .disabled(busy)
                } footer: {
                    Text("Borra tu cuenta del servidor. Tu rutina y tu historial de este iPhone no se borran.")
                }
            }
        }
        .navigationTitle("Cuenta")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            username = account.session?.username ?? ""
            name = account.session?.name ?? ""
        }
        .alert("¿Borrar tu cuenta?", isPresented: $confirmDelete) {
            Button("Borrar", role: .destructive) { Task { await deleteAccount() } }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("Se borran tu perfil y tus publicaciones del servidor. No se puede deshacer.")
        }
    }

    private func save() async {
        busy = true
        do {
            try await account.updateProfile(username: username, name: name)
            message = "Cambios guardados"
        } catch {
            account.handle(error)
            message = error.localizedDescription
        }
        busy = false
    }

    private func deleteAccount() async {
        busy = true
        do {
            try await account.deleteAccount()
            dismiss()
        } catch {
            account.handle(error)
            message = error.localizedDescription
        }
        busy = false
    }
}

/// "Continuar con Google": si la cuenta ya existe entra directo; si es nueva pide el @usuario.
struct GoogleSignInButton: View {
    var onPending: (PendingGoogleAccount) -> Void
    var onSignedIn: () -> Void = {}
    @State private var auth = GoogleAuth()
    @State private var busy = false
    @State private var error: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Button {
                Task { await signIn() }
            } label: {
                HStack {
                    if busy { ProgressView() } else { Image(systemName: "g.circle.fill") }
                    Text("Continuar con Google").fontWeight(.semibold)
                }
                .frame(maxWidth: .infinity, minHeight: 48)
            }
            .buttonStyle(.bordered)
            .disabled(busy)
            if let error { Text(error).font(.footnote).foregroundStyle(Palette.red) }
        }
    }

    private func signIn() async {
        busy = true
        error = nil
        do {
            if let token = try await auth.idToken() {
                if let pending = try await AccountStore.shared.loginWithGoogle(idToken: token) {
                    onPending(pending)
                } else {
                    onSignedIn()
                }
            }
        } catch {
            self.error = error.localizedDescription
        }
        busy = false
    }
}

/// Primera vez con Google: elegir el @usuario (y el nombre, con el de Google sugerido).
struct GoogleUsernameView: View {
    let pending: PendingGoogleAccount
    @Environment(\.dismiss) private var dismiss
    @State private var username = ""
    @State private var name = ""
    @State private var busy = false
    @State private var error: String?
    @State private var loaded = false

    private var usernameError: String? { AccountRules.usernameError(AccountRules.normalizeUsername(username)) }
    private var nameError: String? { name.count > AccountRules.nameMax ? "Máximo \(AccountRules.nameMax) caracteres" : nil }

    var body: some View {
        Form {
            Section {
                VStack(alignment: .leading, spacing: 4) {
                    TextField("@usuario", text: $username)
                        .keyboardType(.asciiCapable)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    if !username.isEmpty, let usernameError { Text(usernameError).font(.caption).foregroundStyle(Palette.red) }
                }
                VStack(alignment: .leading, spacing: 4) {
                    TextField("Nombre (opcional)", text: $name)
                    if let nameError { Text(nameError).font(.caption).foregroundStyle(Palette.red) }
                }
            } footer: {
                VStack(alignment: .leading, spacing: 6) {
                    Text("Tu cuenta de Google ya está confirmada. Elige cómo te verán: tu @usuario y tu nombre los ven las demás personas; tu correo no.")
                    if let error { Text(error).foregroundStyle(Palette.red) }
                }
            }
            Section {
                Button {
                    Task { await submit() }
                } label: {
                    HStack {
                        Text("Crear cuenta")
                        if busy { Spacer(); ProgressView() }
                    }
                }
                .disabled(busy || usernameError != nil || nameError != nil)
            }
        }
        .navigationTitle("Elige tu @usuario")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } } }
        .onAppear {
            guard !loaded else { return }
            name = pending.suggestedName
            loaded = true
        }
    }

    private func submit() async {
        busy = true
        error = nil
        do {
            try await AccountStore.shared.finishGoogleAccount(pending, username: username, name: name)
            dismiss()
        } catch {
            self.error = error.localizedDescription
        }
        busy = false
    }
}
