//
//  Cx.swift
//  商贸助手 · iOS 学习通（超星）协议（移植自 Android Cx.java）
//  登录 / 课程列表 / 通知 / 学习通课表
//

import Foundation
import CommonCrypto

final class Cx {
    static let shared = Cx()

    private let passKey = "u2oh6Vu^HWe4_AES"
    private let ua = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/118.0.0.0 Mobile Safari/537.36"
    private let passport = "https://passport2.chaoxing.com"
    private let scheduleHost = "https://kb.chaoxing.com"
    private let noticeHost = "https://notice.chaoxing.com"

    private let userKey = "cx_user"
    private let passStoreKey = "cx_pass"

    var savedUser: String { UserDefaults.standard.string(forKey: userKey) ?? "" }
    var savedPass: String { UserDefaults.standard.string(forKey: passStoreKey) ?? "" }

    private func enc(_ text: String) -> String {
        let key = Array(passKey.utf8)
        let input = Array(text.utf8)
        var out = [UInt8](repeating: 0, count: input.count + kCCBlockSizeAES128)
        var outLen = 0
        let n = input.count
        let st = CCCrypt(CCOperation(kCCEncrypt), CCAlgorithm(kCCAlgorithmAES),
                         CCOptions(kCCOptionPKCS7Padding), key, key.count, key,
                         input, n, &out, out.count, &outLen)
        guard st == kCCSuccess else { return "" }
        return Data(out.prefix(outLen)).base64EncodedString()
    }

    private func pct(_ s: String) -> String {
        return s.addingPercentEncoding(withAllowedCharacters: .alphanumerics) ?? s
    }

    private func syncRequest(_ urlString: String, method: String = "GET", body: String? = nil, referer: String? = nil) -> Data? {
        guard let url = URL(string: urlString) else { return nil }
        var req = URLRequest(url: url)
        req.httpMethod = method
        req.timeoutInterval = 20
        req.setValue(ua, forHTTPHeaderField: "User-Agent")
        req.setValue("application/json, text/javascript, */*; q=0.01", forHTTPHeaderField: "Accept")
        if method == "POST" {
            req.setValue("application/x-www-form-urlencoded; charset=UTF-8", forHTTPHeaderField: "Content-Type")
            req.setValue("XMLHttpRequest", forHTTPHeaderField: "X-Requested-With")
            req.httpBody = (body ?? "").data(using: .utf8)
        }
        if let r = referer { req.setValue(r, forHTTPHeaderField: "Referer") }
        var out: Data?
        let sem = DispatchSemaphore(value: 0)
        URLSession.shared.dataTask(with: req) { data, _, _ in
            out = data
            sem.signal()
        }.resume()
        _ = sem.wait(timeout: .now() + 25)
        return out
    }

    private func jsonStr(_ obj: Any) -> String {
        if let d = try? JSONSerialization.data(withJSONObject: obj, options: []),
           let s = String(data: d, encoding: .utf8) { return s }
        return "{}"
    }

    private func clean(_ s: String) -> String {
        return s.replacingOccurrences(of: "\u{00a0}", with: " ").trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private func strip(_ s: String) -> String {
        var t = s.replacingOccurrences(of: "<[^>]+>", with: " ", options: .regularExpression)
        t = t.replacingOccurrences(of: "&nbsp;", with: " ")
        t = t.replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression)
        return clean(t)
    }

    private func parseWeeks(_ raw: String, fallback: Int?) -> [Int] {
        var set = Set<Int>()
        for part in raw.components(separatedBy: CharacterSet(charactersIn: ",，;；")) {
            let s = part.trimmingCharacters(in: .whitespaces)
            if s.isEmpty { continue }
            if let m = try? NSRegularExpression(pattern: "^(\\d+)\\s*-\\s*(\\d+)$").firstMatch(in: s, range: NSRange(s.startIndex..., in: s)),
               let r1 = Range(m.range(at: 1), in: s), let r2 = Range(m.range(at: 2), in: s),
               let a = Int(s[r1]), let b = Int(s[r2]) {
                if a <= b { for i in a...b { set.insert(i) } }
            } else if let re = try? NSRegularExpression(pattern: "\\d+") {
                for m in re.matches(in: s, range: NSRange(s.startIndex..., in: s)) {
                    if let r = Range(m.range, in: s), let v = Int(s[r]) { set.insert(v) }
                }
            }
        }
        if set.isEmpty, let f = fallback { set.insert(f) }
        return set.filter { $0 > 0 }.sorted()
    }

    // MARK: - 登录

    func login(_ account: String, _ password: String) -> String {
        let page = passport + "/login?fid=&refer=https%3A%2F%2Fi.chaoxing.com"
        _ = syncRequest(page, method: "GET")
        let body = [
            "fid=-1",
            "uname=\(pct(enc(account)))",
            "password=\(pct(enc(password)))",
            "refer=https%3A%2F%2Fi.chaoxing.com",
            "t=true", "forbidotherlogin=0", "validate=",
            "doubleFactorLogin=0", "independentId=0", "independentNameId=0"
        ].joined(separator: "&")
        guard let d = syncRequest(passport + "/fanyalogin", method: "POST", body: body, referer: page),
              let j = try? JSONSerialization.jsonObject(with: d) as? [String: Any] else {
            return jsonStr(["ok": false, "msg": "登录失败：没有返回"])
        }
        let ok = (j["status"] as? Bool) ?? false
        let msg = (j["msg2"] as? String) ?? (ok ? "登录成功" : "账号或密码错误")
        if ok {
            UserDefaults.standard.set(account.trimmingCharacters(in: .whitespaces), forKey: userKey)
            UserDefaults.standard.set(password, forKey: passStoreKey)
        }
        return jsonStr(["ok": ok, "msg": msg])
    }

    // MARK: - 我的课程

    func courses() -> String {
        guard let d = syncRequest("https://mooc1-api.chaoxing.com/mycourse/backclazzdata?view=json&rss=1",
                                  referer: "https://mooc1.chaoxing.com/"),
              let j = try? JSONSerialization.jsonObject(with: d) as? [String: Any],
              let chs = j["channelList"] as? [[String: Any]] else { return "[]" }
        var out: [[String: Any]] = []
        for ch in chs {
            guard let content = ch["content"] as? [String: Any],
                  let course = content["course"] as? [String: Any],
                  let arr = course["data"] as? [[String: Any]] else { continue }
            for dd in arr {
                let name = (dd["name"] as? String) ?? ""
                let cid = "\(dd["id"] ?? "")"
                if name.isEmpty || cid.isEmpty || cid == "" { continue }
                var clazzid = ""
                if let sq = dd["courseSquareUrl"] as? String, let r = sq.range(of: "classId=") {
                    var t = String(sq[r.upperBound...])
                    if let a = t.firstIndex(of: "&") { t = String(t[..<a]) }
                    clazzid = t
                }
                out.append([
                    "name": name,
                    "courseId": cid,
                    "clazzid": clazzid,
                    "teacher": (dd["teacherfactor"] as? String) ?? ""
                ])
            }
        }
        return jsonStr(out)
    }

    // MARK: - 通知 / 作业

    func notices(_ maxPages: Int) -> String {
        var all: [[String: Any]] = []
        var lastId = ""
        let pages = max(1, maxPages)
        for _ in 0..<pages {
            let body = [
                "type=0", "notice_type=0", "lastValue=\(pct(lastId))", "sort=0",
                "folderUUID=", "kw=", "startTime=", "endTime=", "gKw=",
                "gName=", "year=", "tag=", "fidsCode=",
                "filterSenderPuids=", "filterTags="
            ].joined(separator: "&")
            guard let d = syncRequest(noticeHost + "/pc/notice/getNoticeList", method: "POST",
                                      body: body, referer: noticeHost + "/pc/notice/myNotice"),
                  let j = try? JSONSerialization.jsonObject(with: d) as? [String: Any] else { break }
            if ((j["status"] as? Bool) ?? false) == false { break }
            guard let n = j["notices"] as? [String: Any],
                  let list = n["list"] as? [[String: Any]], !list.isEmpty else { break }
            for it in list {
                if all.count >= 20 { break }
                let read = it["isread"]
                let unread = read == nil || "\(read ?? "")" == "0" || "\(read ?? "")" == "false"
                all.append([
                    "id": (it["idCode"] as? String) ?? (it["id"] as? String) ?? "\(all.count)",
                    "title": String(strip((it["title"] as? String) ?? "").prefix(140)),
                    "content": String(strip((it["content"] as? String) ?? "").prefix(240)),
                    "sender": strip((it["createrName"] as? String) ?? ""),
                    "time": (it["completeTime"] as? String) ?? "",
                    "unread": unread
                ])
            }
            let next = (n["lastGetId"] as? String) ?? ""
            if ((n["lastPage"] as? Bool) ?? false) || next.isEmpty || next == lastId { break }
            lastId = next
        }
        return jsonStr(["ok": true, "list": all])
    }

    // MARK: - 学习通课表

    func schedule(_ week: Int) -> String {
        let body = week > 0 ? "week=\(week)" : ""
        guard let d = syncRequest(scheduleHost + "/pc/curriculum/getMyLessons", method: "POST",
                                  body: body, referer: scheduleHost + "/pc/curriculum/index"),
              let j = try? JSONSerialization.jsonObject(with: d) as? [String: Any] else {
            return jsonStr(["ok": false, "msg": "课表接口没返回"])
        }
        if ((j["result"] as? Int) ?? -1) != 1 {
            return jsonStr(["ok": false, "msg": (j["msg"] as? String) ?? "课表接口返回失败"])
        }
        let data = (j["data"] as? [String: Any]) ?? [:]
        let cur = (data["curriculum"] as? [String: Any]) ?? [:]
        var courses: [[String: Any]] = []
        if let arr = data["lessonArray"] as? [[String: Any]] {
            for (i, it) in arr.enumerated() {
                let name = clean((it["name"] as? String) ?? (it["courseName"] as? String) ?? "")
                if name.isEmpty { continue }
                var day = (it["dayOfWeek"] as? Int) ?? 1
                if day < 1 || day > 7 { day = 1 }
                var begin = (it["beginNumber"] as? Int) ?? 1
                if begin < 1 { begin = 1 }
                var len = (it["length"] as? Int) ?? 1
                if len < 1 { len = 1 }
                let weeks = parseWeeks((it["weeks"] as? String) ?? "", fallback: week > 0 ? week : nil)
                courses.append([
                    "id": "cx" + clean((it["lessonId"] as? String) ?? (it["id"] as? String) ?? "\(i)"),
                    "name": name,
                    "teacher": clean((it["teacherName"] as? String) ?? ""),
                    "room": clean((it["location"] as? String) ?? ""),
                    "day": day,
                    "start": begin,
                    "span": len,
                    "weeks": weeks,
                    "source": "cx"
                ])
            }
        }
        return jsonStr([
            "ok": true,
            "courses": courses,
            "schoolYear": clean((cur["schoolYear"] as? String) ?? ""),
            "semester": clean((cur["semester"] as? String) ?? ""),
            "userName": clean((cur["userName"] as? String) ?? ""),
            "className": clean((cur["className"] as? String) ?? (cur["class_name"] as? String) ?? ""),
            "currentWeek": (cur["realCurrentWeek"] as? Int) ?? (cur["currentWeek"] as? Int) ?? 0,
            "maxWeek": (cur["maxWeek"] as? Int) ?? 20,
            "periods": cur["lessonTimeConfigArray"] ?? []
        ])
    }
}
