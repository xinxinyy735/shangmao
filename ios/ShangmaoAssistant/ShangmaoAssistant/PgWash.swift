//
//  PgWash.swift
//  商贸助手 · iOS 胖乖洗衣（qiekj）协议（移植自 Android PgWash.java）
//  签名 sha256("appSecret=..&channel=..&timestamp=..&token=..&version=..&<path>")
//

import Foundation
import CryptoKit

final class PgWash {
    static let shared = PgWash()

    private let base = "https://userapi.qiekj.com"
    private let appSecret = "nFU9pbG8YQoAe1kFh+E7eyrdlSLglwEJeA0wwHB1j5o="
    private let channel = "android_app"
    private let version = "1.151.1"
    private let category = "wash"
    private let ua = "QEUser/1.151.1 (com.qiekj.user; build:402; Android 13; userChannel:android_app; version:1.151.1) OkHttp/4.12.0"
    private let lat = "39.903179"
    private let lng = "116.397755"
    private let riskPaths: Set<String> = ["/trade/create", "/goods/water/unlock", "/goods/shower/unlock"]

    private let tokenKey = "pg_token"
    private let phoneKey = "pg_phone"

    var storedToken: String {
        get { UserDefaults.standard.string(forKey: tokenKey) ?? "" }
        set { UserDefaults.standard.set(newValue, forKey: tokenKey) }
    }
    var token: String {
        let t = storedToken.trimmingCharacters(in: .whitespaces)
        return t.isEmpty ? "guest" : t
    }
    var hasToken: Bool { !storedToken.trimmingCharacters(in: .whitespaces).isEmpty }

    private func sha256(_ s: String) -> String {
        let d = SHA256.hash(data: Data(s.utf8))
        return d.map { String(format: "%02x", $0) }.joined()
    }

    private func enc(_ s: String) -> String {
        return s.addingPercentEncoding(withAllowedCharacters: .alphanumerics) ?? s
    }

    private func nowMs() -> String {
        return String(Int(Date().timeIntervalSince1970 * 1000))
    }

    // MARK: - 底层请求

    func call(_ path: String, _ fields: [(String, String)]) -> [String: Any]? {
        let tok = token
        let ts = nowMs()
        let sign = sha256("appSecret=\(appSecret)&channel=\(channel)&timestamp=\(ts)&token=\(tok)&version=\(version)&\(path)")

        var body = fields.map { "\(enc($0.0))=\(enc($0.1))" }.joined(separator: "&")
        if !fields.contains(where: { $0.0 == "token" }) {
            if !body.isEmpty { body += "&" }
            body += "token=" + enc(tok)
        }

        guard let url = URL(string: base + path) else { return nil }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.timeoutInterval = 20
        req.setValue(tok, forHTTPHeaderField: "Authorization")
        req.setValue(version, forHTTPHeaderField: "Version")
        req.setValue(channel, forHTTPHeaderField: "channel")
        req.setValue(ts, forHTTPHeaderField: "timestamp")
        req.setValue(sign, forHTTPHeaderField: "sign")
        req.setValue("Xiaomi", forHTTPHeaderField: "phoneBrand")
        req.setValue("tgu-1", forHTTPHeaderField: "deviceId")
        req.setValue("tgu-imei", forHTTPHeaderField: "imei")
        req.setValue(category, forHTTPHeaderField: "categoryCode")
        req.setValue(lat, forHTTPHeaderField: "lat")
        req.setValue(lng, forHTTPHeaderField: "lng")
        req.setValue(ua, forHTTPHeaderField: "User-Agent")
        req.setValue("application/x-www-form-urlencoded;charset=UTF-8", forHTTPHeaderField: "Content-Type")
        if riskPaths.contains(path) {
            let riskRaw = "appSecret=\(appSecret)&categoryCode=\(category)&channel=\(channel)&imei=tgu-imei&lat=\(lat)&lng=\(lng)&timestamp=\(ts)&token=\(tok)&version=\(version)&\(path)"
            req.setValue(sha256(riskRaw), forHTTPHeaderField: "orderRiskSign")
            req.setValue(ts, forHTTPHeaderField: "orderRiskTimestamp")
        }
        req.httpBody = body.data(using: .utf8)

        var out: [String: Any]?
        let sem = DispatchSemaphore(value: 0)
        URLSession.shared.dataTask(with: req) { data, _, _ in
            if let d = data, let j = try? JSONSerialization.jsonObject(with: d) as? [String: Any] {
                out = j
            }
            sem.signal()
        }.resume()
        _ = sem.wait(timeout: .now() + 20)
        return out
    }

    private func jsonString(_ obj: [String: Any]) -> String {
        if let d = try? JSONSerialization.data(withJSONObject: obj, options: []),
           let s = String(data: d, encoding: .utf8) {
            return s
        }
        return "{\"ok\":false,\"msg\":\"序列化失败\"}"
    }

    // MARK: - 登录

    func sendCode(_ phone: String) -> String {
        let r = call("/common/sms/sendCode", [("phone", phone), ("template", "1")])
        let ok = r != nil && ((r?["code"] as? Int) ?? -1) == 0
        let msg = r == nil ? "没返回" : ((r?["msg"] as? String) ?? (ok ? "已发送" : "发送失败"))
        return jsonString(["ok": ok, "msg": msg])
    }

    func login(_ phone: String, _ verify: String) -> String {
        let r = call("/user/reg", [("channel", channel), ("phone", phone), ("verify", verify)])
        let d = r?["data"] as? [String: Any]
        let tok = (d?["token"] as? String) ?? ""
        let ok = r != nil && ((r?["code"] as? Int) ?? -1) == 0 && !tok.isEmpty
        if ok {
            storedToken = tok
            UserDefaults.standard.set(phone, forKey: phoneKey)
            return jsonString(["ok": true, "msg": "登录成功", "token": tok])
        }
        return jsonString(["ok": false, "msg": (r?["msg"] as? String) ?? "登录失败"])
    }

    // MARK: - 设备查询

    func normalizeCode(_ raw: String) -> String {
        let s = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if s.isEmpty { return "" }
        if let r = s.range(of: "NQT=") {
            var t = String(s[r.upperBound...])
            if let a = t.firstIndex(of: "&") { t = String(t[..<a]) }
            return t
        }
        if let r = s.range(of: "SN=") {
            var t = String(s[r.upperBound...])
            if let a = t.firstIndex(of: "&") { t = String(t[..<a]) }
            return t
        }
        return s
    }

    private func statusKind(errCode: String, remain: Int) -> String {
        if errCode.isEmpty && remain == 0 { return "idle" }
        if errCode == "2" || remain > 0 { return "running" }
        if errCode == "7" { return "reserved" }
        if errCode == "4111" { return "disabled" }
        if errCode == "4204" || errCode == "99" { return "offline" }
        if errCode == "-100" || errCode == "4000" || errCode == "4107" || errCode == "5023" { return "fault" }
        return "unknown"
    }

    private func errCodeString(_ v: Any?) -> String {
        if let v = v {
            if let i = v as? Int { return String(i) }
            if let s = v as? String { return s }
            return "\(v)"
        }
        return ""
    }

    func detailOnly(_ goodsId: String) -> [String: Any] {
        let det = call("/goods/normal/details", [("goodsId", goodsId)])
        guard let dd = det?["data"] as? [String: Any] else {
            return ["ok": false, "msg": "查不到设备"]
        }
        let errCode = errCodeString(dd["deviceErrorCode"])
        let remain = max(0, (dd["remainTime"] as? Int) ?? 0)
        return [
            "ok": true,
            "goodsId": goodsId,
            "name": (dd["name"] as? String) ?? "",
            "status": statusKind(errCode: errCode, remain: remain),
            "remain": remain
        ]
    }

    func query(_ raw: String) -> String {
        let code = normalizeCode(raw)
        if code.isEmpty { return jsonString(["ok": false, "msg": "先扫码或粘贴机器码"]) }
        guard let scan = call("/goods/scan/v2", [("NQT", code)]) else {
            return jsonString(["ok": false, "msg": "扫码接口没返回"])
        }
        let scanCode = (scan["code"] as? Int) ?? -1
        if scanCode != 0 {
            return jsonString(["ok": false, "msg": (scan["msg"] as? String) ?? "扫码失败", "code": scanCode])
        }
        let sd = scan["data"] as? [String: Any]
        let goodsId = (sd?["id"] as? String) ?? ""
        if goodsId.isEmpty { return jsonString(["ok": false, "msg": "这台机器没绑定商家"]) }

        let det = call("/goods/normal/details", [("goodsId", goodsId)])
        let dd = det?["data"] as? [String: Any]
        let sku = call("/goods/normal/skus", [("goodsId", goodsId)])
        let skus = (sku?["data"] as? [[String: Any]]) ?? []

        let errCode = errCodeString(dd?["deviceErrorCode"])
        let remain = max(0, (dd?["remainTime"] as? Int) ?? 0)
        var out: [String: Any] = [
            "ok": true,
            "goodsId": goodsId,
            "name": (dd?["name"] as? String) ?? "",
            "orgName": (dd?["orgName"] as? String) ?? "",
            "category": (sd?["categoryName"] as? String) ?? "洗衣机",
            "status": statusKind(errCode: errCode, remain: remain),
            "remain": remain,
            "errCode": errCode,
            "errMsg": (dd?["deviceErrorMsg"] as? String) ?? "",
            "tel": (dd?["serviceTelephone"] as? String) ?? "",
            "skus": skus
        ]
        out["ok"] = true
        return jsonString(out)
    }

    // MARK: - 下单 / 支付

    func createTrade(goodsId: String, skuId: String, orgId: String) -> String {
        let promotions = "[{\"assetId\":\"0\",\"oldPromotionId\":\"3482\",\"orgId\":\"\(orgId)\",\"promotionId\":\"0\",\"promotionType\":\"4\"}]"
        let items = "[{\"amount\":\"1\",\"goodsId\":\"\(goodsId)\",\"num\":\"1\",\"skuId\":\"\(skuId)\",\"soldType\":\"1\"}]"
        let r = call("/trade/create", [("promotions", promotions), ("items", items)])
        let ok = r != nil && ((r?["code"] as? Int) ?? -1) == 0
        var out: [String: Any] = ["ok": ok, "msg": (r?["msg"] as? String) ?? (ok ? "下单成功" : "下单失败")]
        if ok {
            let d = r?["data"] as? [String: Any]
            out["orderNo"] = (d?["orderId"] as? String) ?? ""
        } else if let r = r {
            out["code"] = (r["code"] as? Int) ?? -1
            if let d = r["data"] as? [String: Any] {
                out["incompleteOrderId"] = (d["incompleteOrderId"] as? String) ?? ""
            }
        }
        return jsonString(out)
    }

    func prePay(orderNo: String, payType: Int) -> String {
        let r = call("/pay/unify/prePay", [("orderNo", orderNo), ("payType", String(payType))])
        let ok = r != nil && ((r?["code"] as? Int) ?? -1) == 0
        let d = r?["data"] as? [String: Any]
        var out: [String: Any] = [
            "ok": ok,
            "msg": (r?["msg"] as? String) ?? (ok ? "ok" : "取支付串失败"),
            "prepayParam": (d?["prepayParam"] as? String) ?? ""
        ]
        if let list = d?["payTypeList"] { out["payTypeList"] = list }
        return jsonString(out)
    }

    func walletPay(orderNo: String) -> String {
        let r = call("/pay/unify/pay", [("orderNo", orderNo), ("payType", "2")])
        let ok = r != nil && ((r?["code"] as? Int) ?? -1) == 0
        return jsonString(["ok": ok, "msg": (r?["msg"] as? String) ?? (ok ? "支付成功" : "余额支付失败")])
    }

    func payStatus(orderNo: String, payType: Int) -> String {
        let r = call("/order/pay_status", [("orderNo", orderNo), ("payType", String(payType))])
        let paid = (r?["data"] as? Bool) ?? false
        let ok = r != nil && ((r?["code"] as? Int) ?? -1) == 0
        return jsonString(["ok": ok, "paid": paid, "msg": (r?["msg"] as? String) ?? (paid ? "已支付" : "未支付")])
    }
}
