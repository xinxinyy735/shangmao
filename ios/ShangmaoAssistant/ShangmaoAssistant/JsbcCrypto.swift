//
//  JsbcCrypto.swift
//  商贸助手 · iOS  CAS 登录密码加密（对应 jsbc-client.mjs encryptPassword）
//
import Foundation
import CommonCrypto

enum JsbcCrypto {
    private static let chars = Array("ABCDEFGHJKMNPQRSTWXYZabcdefhijkmnprstwxyz2345678")

    static func rand(_ n: Int) -> String {
        var s = ""
        for _ in 0..<n { s.append(chars[Int.random(in: 0..<chars.count)]) }
        return s
    }

    static func encrypt(pwd: String, salt: String) -> String {
        let key = Array(salt.utf8)
        guard key.count == 16 else { return "" }
        let iv = Array(rand(16).utf8)
        let data = Array((rand(64) + pwd).utf8)
        var out = [UInt8](repeating: 0, count: data.count + kCCBlockSizeAES128)
        var outLen = 0
        let st = CCCrypt(CCOperation(kCCEncrypt), CCAlgorithm(kCCAlgorithmAES),
                         CCOptions(kCCOptionPKCS7Padding),
                         key, key.count, iv,
                         data, data.count,
                         &out, out.count, &outLen)
        guard st == kCCSuccess else { return "" }
        return Data(out.prefix(outLen)).base64EncodedString()
    }
}
