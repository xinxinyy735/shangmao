//
//  Reporter.swift
//  商贸助手 · iOS
//
//  「向开发者报告问题」：和安卓版 **同一套文件格式**（TguReport v2），
//  所以电脑上的 TguDecrypt.exe 可以直接解开 iOS 生成的报告。
//
//  格式：magic "TGURPT2" | rsaLen(2, 大端) | RSA(PKCS#1 v1.5, 加密的 32B AES key)
//        | iv(16) | mac(32) | AES-256-CBC 正文
//  安全模型：App 里只有公钥，没有私钥，也没有任何解密代码。
//
import Foundation
import Security
import CommonCrypto
import UIKit

final class Reporter {

    /// 开发者公钥（X.509 SubjectPublicKeyInfo，Base64）——和安卓 Report.java 里的同一个
    private let pubB64 = "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAuGmbPd1P/6OmEYUO1OLCjN6B0nlRnZ8CzQlI10D7x0GZ4e5yNruIf2MHjjA+eQcbNNhxs2K1hqY6mmkXZeR/sdQh4kvL+gPG4TbVpqmg3hGC19lG2Z8etQ9Mwq6CVT1zAX9h0asylYcvMpWUQ/ItXQt6bbHcotOFaUtycqQAMHIgRXzICuK1FPim1ekKPpxvLzBYubG+aVbjmM7s5Q5O2avjR/4tqgrkETDqn8Oqd8dq/i2zA/jJwtiSAmq/Qe7XvGSddRoI7Sl5j9It7+qKluylzfcbAoukH1Q6A08g1I/WwVqdi8a95V4MF4pju0YmIsHoZt/Swe9rZ6lPEcNobQIDAQAB"

    enum ReportError: Error {
        case publicKey
        case crypto
        case write
    }

    func writeReport(extra: [String: Any]) throws -> URL {
        var body: [String: Any] = [
            "kind": "tgu-report",
            "version": 2,
            "time": timestamp(),
            "timezone": TimeZone.current.identifier,
            "package": Bundle.main.bundleIdentifier ?? "cn.tgu.shangmao",
            "platform": "ios",
            "versionName": Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "",
            "versionCode": Int(Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "0") ?? 0,
            "model": deviceModel(),
            "systemName": UIDevice.current.systemName,
            "androidRelease": "",              // 保持字段名兼容，值是空
            "sdk": "",                          // 同上
            "androidVersion": UIDevice.current.systemVersion,
            "screen": screenInfo(),
            "locale": Locale.current.identifier,
            "batteryExempt": true,
            "runLogs": Logger.shared.dumpRunLogs(),
            "crash": Logger.shared.dumpCrashLogs()
        ]
        for (k, v) in extra { body[k] = v }

        let plain = try JSONSerialization.data(withJSONObject: body, options: [])
        let payload = try encrypt(plain)

        let dir = FileManager.default.documentsDir.appendingPathComponent("问题报告", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        let name = "report-\(fileStamp()).tgu"
        let url = dir.appendingPathComponent(name)
        do {
            try payload.write(to: url)
            Logger.shared.i("report saved: \(url.lastPathComponent) \(payload.count)B")
            return url
        } catch {
            throw ReportError.write
        }
    }

    // MARK: - 加密

    private func encrypt(_ plain: Data) throws -> Data {
        let aesKey = randomBytes(32)
        let iv = randomBytes(16)

        // AES-256-CBC/PKCS7
        var ct = Data(count: plain.count + kCCBlockSizeAES128)
        let ctCap = ct.count
        var outLen = 0
        let status: CCCryptorStatus = ct.withUnsafeMutableBytes { (outBytes: UnsafeMutableRawBufferPointer) -> CCCryptorStatus in
            plain.withUnsafeBytes { (inBytes: UnsafeRawBufferPointer) -> CCCryptorStatus in
                aesKey.withUnsafeBytes { (keyBytes: UnsafeRawBufferPointer) -> CCCryptorStatus in
                    iv.withUnsafeBytes { (ivBytes: UnsafeRawBufferPointer) -> CCCryptorStatus in
                        CCCrypt(CCOperation(kCCEncrypt),
                                CCAlgorithm(kCCAlgorithmAES),
                                CCOptions(kCCOptionPKCS7Padding),
                                keyBytes.baseAddress, aesKey.count,
                                ivBytes.baseAddress,
                                inBytes.baseAddress, plain.count,
                                outBytes.baseAddress, ctCap,
                                &outLen)
                    }
                }
            }
        }
        guard status == kCCSuccess else { throw ReportError.crypto }
        ct.removeSubrange(outLen..<ct.count)

        // HMAC-SHA256(iv || ct)，密钥 = SHA256(aesKey || "mac")
        let macKey = sha256(aesKey + "mac".data(using: .utf8)!)
        var mac = Data(count: Int(CC_SHA256_DIGEST_LENGTH))
        mac.withUnsafeMutableBytes { macBytes in
            let ctx = UnsafeMutablePointer<CCHmacContext>.allocate(capacity: 1)
            defer { ctx.deallocate() }
            macKey.withUnsafeBytes { mk in
                CCHmacInit(ctx, CCHmacAlgorithm(kCCHmacAlgSHA256), mk.baseAddress, macKey.count)
            }
            iv.withUnsafeBytes { ivb in CCHmacUpdate(ctx, ivb.baseAddress, iv.count) }
            ct.withUnsafeBytes { ctb in CCHmacUpdate(ctx, ctb.baseAddress, ct.count) }
            CCHmacFinal(ctx, macBytes.baseAddress)
        }

        // RSA/PKCS#1 v1.5 加密 AES 密钥
        guard let key = try rsaPublicKey() else { throw ReportError.publicKey }
        var error: Unmanaged<CFError>?
        guard let rsaCtCF = SecKeyCreateEncryptedData(key, .rsaEncryptionPKCS1,
                                                      aesKey as CFData, &error) else {
            NSLog("tgu rsa encrypt failed: \(String(describing: error))")
            throw ReportError.crypto
        }
        let rsaCt = rsaCtCF as Data

        var out = Data("TGURPT2".utf8)
        out.append(UInt8((rsaCt.count >> 8) & 0xFF))
        out.append(UInt8(rsaCt.count & 0xFF))
        out.append(rsaCt)
        out.append(iv)
        out.append(mac)
        out.append(ct)
        return out
    }

    /// 把 X.509 SPKI 的 Base64 转成 SecKey（iOS 10+ 直接吃 SPKI DER；
    /// 万一失败再退到「剥掉 SPKI 头、用 PKCS#1 包一层」的老办法）
    private func rsaPublicKey() throws -> SecKey? {
        guard let der = Data(base64Encoded: pubB64) else { return nil }
        let attrs: [String: Any] = [
            kSecAttrKeyType as String: kSecAttrKeyTypeRSA,
            kSecAttrKeyClass as String: kSecAttrKeyClassPublic,
            kSecAttrKeySizeInBits as String: 2048
        ]
        var error: Unmanaged<CFError>?
        if let key = SecKeyCreateWithData(der as CFData, attrs as CFDictionary, &error) {
            return key
        }
        Logger.shared.w("report: SPKI 直读失败，尝试 PKCS#1 包装")

        // SPKI: 30 82 01 22 30 0D 06 09 ... 03 82 01 0F 00 <RSAPublicKey>
        guard let bitString = der.range(of: Data([0x03, 0x82])) else { return nil }
        var idx = der.distance(from: der.startIndex, to: bitString.lowerBound) + 4
        idx += 1                                  // BIT STRING 的 unused-bits 字节
        guard idx < der.count else { return nil }
        let pkcs1 = der.subdata(in: idx..<der.count)
        let len = pkcs1.count
        var wrapped = Data([0x30, 0x82, UInt8((len >> 8) & 0xFF), UInt8(len & 0xFF)])
        wrapped.append(pkcs1)
        error = nil
        return SecKeyCreateWithData(wrapped as CFData, attrs as CFDictionary, &error)
    }
    // MARK: - 工具

    private func randomBytes(_ n: Int) -> Data {
        var d = Data(count: n)
        _ = d.withUnsafeMutableBytes { SecRandomCopyBytes(kSecRandomDefault, n, $0.baseAddress!) }
        return d
    }

    private func sha256(_ data: Data) -> Data {
        var digest = Data(count: Int(CC_SHA256_DIGEST_LENGTH))
        digest.withUnsafeMutableBytes { out in
            data.withUnsafeBytes { src in
                _ = CC_SHA256(src.baseAddress, CC_LONG(data.count), out.baseAddress)
            }
        }
        return digest
    }

    private func timestamp() -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "zh_CN")
        f.dateFormat = "yyyy-MM-dd HH:mm:ss"
        return f.string(from: Date())
    }

    private func fileStamp() -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "zh_CN")
        f.dateFormat = "yyyyMMdd-HHmmss"
        return f.string(from: Date())
    }

    private func deviceModel() -> String {
        var sysinfo = utsname()
        uname(&sysinfo)
        let machine = withUnsafeBytes(of: &sysinfo.machine) { ptr -> String in
            let bytes = ptr.bindMemory(to: CChar.self)
            return String(cString: bytes.baseAddress!)
        }
        return machine
    }

    private func screenInfo() -> String {
        let b = UIScreen.main.bounds
        let scale = UIScreen.main.scale
        return "\(Int(b.width * scale))x\(Int(b.height * scale))@\(scale)"
    }
}
