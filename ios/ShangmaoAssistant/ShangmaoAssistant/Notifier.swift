//
//  Notifier.swift
//  商贸助手 · iOS
//
//  上课提醒用本地通知（对应安卓的 Notifier + AlarmManager）。
//  iOS 没有「精确闹钟」权限，全部走 UNCalendarNotificationTrigger，最多排 60 条。
//
import Foundation
import UserNotifications

final class Notifier: NSObject, UNUserNotificationCenterDelegate {

    private let center = UNUserNotificationCenter.current()

    override init() {
        super.init()
        center.delegate = self
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification, withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void) {
        if #available(iOS 14.0, *) {
            completionHandler([.banner, .sound, .badge])
        } else {
            completionHandler([.alert, .sound, .badge])
        }
    }

    func requestAuthorization() {
        center.requestAuthorization(options: [.alert, .sound, .badge]) { granted, error in
            Logger.shared.i("notify auth granted=\(granted) err=\(String(describing: error))")
        }
    }

    func notify(title: String, body: String, in seconds: TimeInterval = 1) {
        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        content.sound = .default
        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: max(1, seconds), repeats: false)
        center.add(UNNotificationRequest(identifier: UUID().uuidString, content: content, trigger: trigger))
    }

    /// 按课程排提醒：days = [1...7]（1=周日，跟 iOS Calendar 一致）
    struct ReminderClass {
        let title: String
        let weekday: Int        // 1...7
        let hour: Int
        let minute: Int
        let room: String
    }

    func schedule(_ classes: [ReminderClass], minutesBefore: Int = 10) {
        center.removeAllPendingNotificationRequests()
        var count = 0
        for c in classes where count < 40 {
            let fireMinuteTotal = c.hour * 60 + c.minute - minutesBefore
            guard fireMinuteTotal >= 0 else { continue }
            var comps = DateComponents()
            comps.weekday = c.weekday
            comps.hour = fireMinuteTotal / 60
            comps.minute = fireMinuteTotal % 60

            let content = UNMutableNotificationContent()
            content.title = "\(minutesBefore) 分钟后上课"
            content.body = c.room.isEmpty ? c.title : "\(c.title) · \(c.room)"
            content.sound = .default

            let trigger = UNCalendarNotificationTrigger(dateMatching: comps, repeats: true)
            let req = UNNotificationRequest(identifier: "cls-\(count)-\(c.weekday)-\(c.hour)-\(c.minute)",
                                            content: content, trigger: trigger)
            center.add(req)
            count += 1
        }
        Logger.shared.i("notify scheduled \(count) classes")
    }
}
