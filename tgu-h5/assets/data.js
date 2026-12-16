/*!
 * Tgu H5 · 初始数据（江苏商贸职业学院 · 2026-2027 学年 第 1 学期）
 *
 * 说明：
 *   1. 课表默认为空：真实课表在 App 里「我的 → 学校门户」登录后抓取。
 *   2. 作息时间两套（冬令/夏令），来自学校《作息时间表（校本部）》2026-10-08 起执行的那张；
 *      春季时间学校还没给，先与冬季相同，拿到后改 spring 即可。
 *   3. 第 1 周周一 = 2026-09-07（门户「教学进程」显示 11/23 属于第 12 周）。
 *   4. 这里没有账号、密码、Cookie。
 */
(function (root) {
  var winter = [
    { i: 1, start: '07:50', end: '08:30' },
    { i: 2, start: '08:40', end: '09:20' },
    { i: 3, start: '09:35', end: '10:15' },
    { i: 4, start: '10:30', end: '11:10' },
    { i: 5, start: '11:20', end: '12:00' },
    { i: 6, start: '13:45', end: '14:25' },
    { i: 7, start: '14:35', end: '15:15' },
    { i: 8, start: '15:35', end: '16:15' },
    { i: 9, start: '16:15', end: '16:55' },
    { i: 10, start: '18:30', end: '19:10' },
    { i: 11, start: '19:10', end: '19:50' },
    { i: 12, start: '20:00', end: '20:40' },
    { i: 13, start: '20:40', end: '21:20' }
  ];

  // 春季（夏令）作息：学校暂未提供，先沿用冬季，setTerm 后只影响显示
  var spring = winter.map(function (p) { return { i: p.i, start: p.start, end: p.end }; });

  root.TGU_DATA = {
    version: '1.2.0',
    profile: {
      name: '',
      school: '江苏商贸职业学院',
      studentId: '',
      city: '南通市'
    },
    semester: {
      label: '2026-2027学年 第1学期',
      start: '2026-09-07',
      totalWeeks: 18
    },
    periods: { winter: winter, spring: spring },
    // 门户里「我的课表 / 我的校园卡 / 图书借阅」卡片上的免登录直达地址
    links: {
      // 学生课表（xskb 才是带周次/教室的那张，jskb 是教师课表）
      timetable: 'https://jwglqz.jsbc.edu.cn/jsxsd/sso.jsp?jumpUrl=/xskb/xskb_list.do',
      card: 'http://onecard.jsbc.edu.cn:28992/berserker-auth/cas/login/wisedu',
      library: 'https://ehall.jsbc.edu.cn/qljfwapp/sys/lwPsTsgApp/*default/index.do#/wgh',
      // 学工服务平台（宿舍服务 → 宿舍卫生 / 报修 在这里）
      xg: 'http://xgxt.jsbc.edu.cn/xsfw/sys/xggzptapp/*default/index.do',
      // 学工里的模块必须由门户签发 ticket，直接开链接会 403；所以宿舍入口统一走门户
      hall: 'https://portal.casb.jsbc.edu.cn:5443/',
      dormHealth: 'https://portal.casb.jsbc.edu.cn:5443/',
      dormRepair: 'https://portal.casb.jsbc.edu.cn:5443/',
      // 学习通 v8（作业 / 考试 / 成绩）
      cx: 'https://v8.chaoxing.com/'
    },
    courses: [],
    todos: [],
    notes: [],
    exams: [],
    dorm: [],
    homework: [],
    settings: {
      term: 'winter',
      remind: true,
      notifyBefore: true,
      notifyOnStart: true,
      remindMinutes: 10,
      weekOffsetNotice: true,
      glass: 50
    }
  };
})(typeof window !== 'undefined' ? window : globalThis);
