//
//  QRScanner.swift
//  商贸助手 · iOS 扫码（胖乖洗衣二维码）
//

import AVFoundation
import UIKit

final class QRScannerController: UIViewController, AVCaptureMetadataOutputObjectsDelegate {
    var onCode: ((String) -> Void)?
    private var session: AVCaptureSession?
    private var preview: AVCaptureVideoPreviewLayer?
    private var done = false

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black
        let item = UINavigationItem(title: "扫描二维码")
        item.rightBarButtonItem = UIBarButtonItem(title: "取消", style: .plain, target: self, action: #selector(close))
        let bar = UINavigationBar(frame: CGRect(x: 0, y: 0, width: view.bounds.width, height: 44))
        bar.items = [item]
        view.addSubview(bar)
        bar.autoresizingMask = [.flexibleWidth]

        let label = UILabel(frame: CGRect(x: 16, y: view.bounds.height - 90, width: view.bounds.width - 32, height: 60))
        label.text = "对准洗衣机上的二维码"
        label.textColor = .white
        label.textAlignment = .center
        label.autoresizingMask = [.flexibleWidth, .flexibleTopMargin]
        view.addSubview(label)

        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized:
            setup()
        case .notDetermined:
            AVCaptureDevice.requestAccess(for: .video) { ok in
                DispatchQueue.main.async { if ok { self.setup() } else { self.close() } }
            }
        default:
            let alert = UIAlertController(title: "没有相机权限", message: "去系统设置里给「商贸助手」打开相机权限", preferredStyle: .alert)
            alert.addAction(UIAlertAction(title: "好", style: .default) { _ in self.close() })
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) { self.present(alert, animated: true) }
        }
    }

    private func setup() {
        let s = AVCaptureSession()
        guard let dev = AVCaptureDevice.default(for: .video),
              let input = try? AVCaptureDeviceInput(device: dev), s.canAddInput(input) else { return }
        s.addInput(input)
        let out = AVCaptureMetadataOutput()
        if s.canAddOutput(out) {
            s.addOutput(out)
            out.setMetadataObjectsDelegate(self, queue: .main)
            out.metadataObjectTypes = [.qr]
        }
        let pl = AVCaptureVideoPreviewLayer(session: s)
        pl.frame = view.bounds
        pl.videoGravity = .resizeAspectFill
        view.layer.addSublayer(pl)
        preview = pl
        session = s
        DispatchQueue.global(qos: .userInitiated).async { s.startRunning() }
    }

    func metadataOutput(_ output: AVCaptureMetadataOutput, didOutput metadataObjects: [AVMetadataObject], from connection: AVCaptureConnection) {
        if done { return }
        if let m = metadataObjects.first as? AVMetadataMachineReadableCodeObject,
           m.type == .qr, let v = m.stringValue, !v.isEmpty {
            done = true
            session?.stopRunning()
            let cb = onCode
            dismiss(animated: true) { cb?(v) }
        }
    }

    @objc private func close() {
        session?.stopRunning()
        dismiss(animated: true)
    }
}
