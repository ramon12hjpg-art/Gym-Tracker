import SwiftUI
import AVFoundation
import ImageIO

/// Cámara de la app para fotos de progreso (como en Android): foto anterior como guía
/// semitransparente, temporizador de 3 o 10 s y cámara frontal o trasera. La foto pasa después a
/// "Nueva foto" para revisarla antes de guardar.
final class CameraModel: NSObject, ObservableObject, AVCapturePhotoCaptureDelegate {
    let session = AVCaptureSession()
    private let output = AVCapturePhotoOutput()
    private let queue = DispatchQueue(label: "gymtracker.camera")
    private var input: AVCaptureDeviceInput?
    @Published var front = false
    @Published var denied = false
    @Published var failed = false
    @Published var captured: UIImage?

    static var available: Bool { AVCaptureDevice.default(for: .video) != nil }

    func start() {
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized: configure()
        case .notDetermined:
            AVCaptureDevice.requestAccess(for: .video) { granted in
                DispatchQueue.main.async {
                    if granted { self.configure() } else { self.denied = true }
                }
            }
        default: denied = true
        }
    }

    func stop() {
        queue.async { if self.session.isRunning { self.session.stopRunning() } }
    }

    func switchCamera() {
        front.toggle()
        configure()
    }

    private func configure() {
        let position: AVCaptureDevice.Position = front ? .front : .back
        queue.async {
            self.session.beginConfiguration()
            self.session.sessionPreset = .photo
            if let old = self.input { self.session.removeInput(old) }
            self.input = nil
            if let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: position),
               let input = try? AVCaptureDeviceInput(device: device), self.session.canAddInput(input) {
                self.session.addInput(input)
                self.input = input
            }
            if !self.session.outputs.contains(self.output), self.session.canAddOutput(self.output) {
                self.session.addOutput(self.output)
            }
            self.session.commitConfiguration()
            let ok = self.input != nil
            if ok && !self.session.isRunning { self.session.startRunning() }
            DispatchQueue.main.async { self.failed = !ok }
        }
    }

    func capture() {
        let mirror = front
        queue.async {
            guard self.input != nil else { return }
            if let connection = self.output.connection(with: .video) {
                if connection.isVideoRotationAngleSupported(90) { connection.videoRotationAngle = 90 }
                // La frontal se guarda como se ve en pantalla (en espejo), igual que la guía.
                if connection.isVideoMirroringSupported {
                    connection.automaticallyAdjustsVideoMirroring = false
                    connection.isVideoMirrored = mirror
                }
            }
            self.output.capturePhoto(with: AVCapturePhotoSettings(), delegate: self)
        }
    }

    func photoOutput(_ output: AVCapturePhotoOutput, didFinishProcessingPhoto photo: AVCapturePhoto, error: Error?) {
        let image = photo.fileDataRepresentation().flatMap(UIImage.init(data:))
        DispatchQueue.main.async {
            if let image { self.captured = image } else { self.failed = true }
        }
    }
}

private struct CameraPreview: UIViewRepresentable {
    let session: AVCaptureSession

    final class PreviewView: UIView {
        override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
        var previewLayer: AVCaptureVideoPreviewLayer { layer as! AVCaptureVideoPreviewLayer }
    }

    func makeUIView(context: Context) -> PreviewView {
        let view = PreviewView()
        view.backgroundColor = .black
        view.previewLayer.session = session
        view.previewLayer.videoGravity = .resizeAspectFill
        return view
    }

    func updateUIView(_ uiView: PreviewView, context: Context) {}
}

struct ProgressCameraView: View {
    let guideFile: String?
    let onCapture: (UIImage) -> Void
    @Environment(\.dismiss) private var dismiss
    @StateObject private var camera = CameraModel()
    @AppStorage("camera.guide") private var showGuide = true
    @AppStorage("camera.timer") private var timer = 0
    @State private var guide: UIImage?
    @State private var countdown: Int?
    @State private var shot: Task<Void, Never>?

    var body: some View {
        VStack(spacing: 14) {
            HStack {
                Button("Cancelar") { dismiss() }
                Spacer()
                Menu {
                    Picker("Temporizador", selection: $timer) {
                        Text("Sin temporizador").tag(0)
                        Text("3 segundos").tag(3)
                        Text("10 segundos").tag(10)
                    }
                } label: {
                    Label(timer == 0 ? "Sin tiempo" : "\(timer) s", systemImage: "timer")
                }
                if guideFile != nil {
                    Button { showGuide.toggle() } label: {
                        Label("Guía", systemImage: showGuide ? "person.crop.rectangle.fill" : "person.crop.rectangle")
                    }
                    .padding(.leading, 12)
                    .accessibilityLabel(showGuide ? "Ocultar foto guía" : "Mostrar foto guía")
                }
            }
            .padding(.horizontal)
            .foregroundStyle(.white)

            ZStack {
                CameraPreview(session: camera.session)
                if showGuide, let guide {
                    Image(uiImage: guide).resizable().scaledToFill()
                        .opacity(0.35)
                        .allowsHitTesting(false)
                }
                if let countdown {
                    Text("\(countdown)")
                        .font(.system(size: 96, weight: .bold, design: .rounded))
                        .foregroundStyle(.white)
                        .shadow(radius: 6)
                }
                if camera.denied || camera.failed {
                    VStack(spacing: 10) {
                        Image(systemName: "camera.fill").font(.largeTitle).foregroundStyle(Palette.muted)
                        Text(camera.denied
                             ? "Gym Tracker no tiene permiso de usar la cámara. Actívalo en Ajustes del iPhone › Gym Tracker › Cámara."
                             : "No se pudo abrir la cámara.")
                            .multilineTextAlignment(.center)
                            .foregroundStyle(.white)
                        if camera.denied, let url = URL(string: UIApplication.openSettingsURLString) {
                            Button("Abrir Ajustes") { UIApplication.shared.open(url) }.foregroundStyle(Palette.green)
                        }
                    }
                    .padding(24)
                }
            }
            .aspectRatio(3 / 4, contentMode: .fit)
            .clipped()

            HStack {
                Color.clear.frame(width: 52, height: 52)
                Spacer()
                Button(action: shoot) {
                    ZStack {
                        Circle().stroke(.white, lineWidth: 4).frame(width: 72, height: 72)
                        Circle().fill(countdown == nil ? .white : Palette.green).frame(width: 60, height: 60)
                    }
                }
                .disabled(camera.denied || camera.failed)
                .accessibilityLabel(countdown == nil ? "Tomar foto" : "Cancelar temporizador")
                Spacer()
                Button { camera.switchCamera() } label: {
                    Image(systemName: "arrow.triangle.2.circlepath.camera")
                        .font(.title2)
                        .frame(width: 52, height: 52)
                        .background(.white.opacity(0.15), in: Circle())
                }
                .foregroundStyle(.white)
                .disabled(countdown != nil || camera.denied)
                .accessibilityLabel(camera.front ? "Usar cámara trasera" : "Usar cámara frontal")
            }
            .padding(.horizontal, 28)
            Spacer(minLength: 0)
        }
        .padding(.top, 8)
        .background(Color.black.ignoresSafeArea())
        .onAppear { camera.start() }
        .onDisappear {
            shot?.cancel()
            camera.stop()
        }
        .task {
            guard let guideFile else { return }
            let name = guideFile
            guide = await Task.detached { PhotoStore.image(name) }.value
        }
        .onChange(of: camera.captured) { _, image in
            if let image { onCapture(image) }
        }
    }

    /// Con temporizador, tocar otra vez durante la cuenta la cancela.
    private func shoot() {
        if countdown != nil {
            shot?.cancel()
            shot = nil
            countdown = nil
            return
        }
        guard timer > 0 else {
            camera.capture()
            return
        }
        let seconds = timer
        shot = Task {
            for left in stride(from: seconds, to: 0, by: -1) {
                countdown = left
                try? await Task.sleep(for: .seconds(1))
                if Task.isCancelled { return }
            }
            countdown = nil
            camera.capture()
        }
    }
}

/// Fecha en que se tomó una foto según su EXIF (o TIFF); nil si no la trae.
enum PhotoMetadata {
    static func originalDate(_ data: Data) -> Date? {
        guard let source = CGImageSourceCreateWithData(data as CFData, nil),
              let props = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any] else { return nil }
        let exif = props[kCGImagePropertyExifDictionary] as? [CFString: Any]
        let tiff = props[kCGImagePropertyTIFFDictionary] as? [CFString: Any]
        let raw = exif?[kCGImagePropertyExifDateTimeOriginal] ?? tiff?[kCGImagePropertyTIFFDateTime]
        guard let text = raw as? String else { return nil }
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "yyyy:MM:dd HH:mm:ss"
        guard let date = formatter.date(from: text), date <= .now else { return nil }
        return date
    }
}
