export function time(days = 0) {
  const d = new Date();
  d.setDate(d.getDate() - days);
  return new Date(d - d.getTimezoneOffset() * 60000)
    .toISOString()
    .slice(0, 19)
    .replace("T", " ");
}

const catalog = [
  ["🎧", "头戴式蓝牙降噪耳机", 189, 1, "续航约 30 小时，附收纳包和充电线。"],
  [
    "📚",
    "考研数学复习全书三册",
    35,
    2,
    "只有第一册有少量铅笔笔记，附配套习题。",
  ],
  ["🚲", "校园通勤自行车 26 寸", 280, 3, "上周刚调过刹车，送车锁和前灯。"],
  ["🎸", "入门民谣吉他 41 寸", 320, 5, "换过一套新弦，含琴包、变调夹和拨片。"],
  ["📷", "复古数码相机", 460, 1, "带两块电池和 32G 存储卡，可现场试拍。"],
  ["🎒", "复古双肩包", 89, 4, "可装 15 寸笔记本，侧袋能放水杯。"],
  ["🏀", "室外训练篮球", 65, 3, "打过五六次，送打气筒。"],
  ["⌨️", "无线机械键盘", 168, 1, "茶轴，支持蓝牙与有线连接，附拔键器。"],
  ["🪴", "宿舍绿植与陶瓷花盆", 15, 4, "好打理，适合窗边散射光。"],
  ["📖", "大学英语六级真题集", 18, 2, "独立试卷，听力材料和解析齐全。"],
  ["🎨", "水彩颜料 24 色套装", 39, 5, "含两支画笔和调色盘，蓝色用过一次。"],
  ["🎾", "网球拍双拍套装", 89, 3, "适合体育课，含拍套和三颗球。"],
  ["🖱️", "静音无线鼠标", 29, 1, "接收器齐全，图书馆使用很安静。"],
  ["☕", "陶瓷马克杯", 12, 4, "毕业清仓，容量 350 毫升。"],
  ["🎹", "便携电子琴", 230, 5, "61 键，含电源和琴架。"],
  ["📕", "高等数学上下册", 24, 2, "重点已标注，适合期末复习。"],
  ["🏸", "碳纤维羽毛球拍", 80, 3, "已穿线，附手胶。"],
];

export function seed() {
  const categories = [
    "数码电子",
    "书籍教材",
    "运动户外",
    "生活用品",
    "兴趣爱好",
  ].map((name, i) => ({ id: i + 1, name, sort: i + 1 }));
  const users = ["林小满", "陈晨", "苏禾", "周远", "管理员"].map(
    (nickname, i) => ({
      id: i + 1,
      nickname,
      username: i === 4 ? "admin" : "student" + (i + 1),
      phone: "1380000000" + (i + 1),
      role: i === 4 ? "ADMIN" : "USER",
      email: "student" + (i + 1) + "@example.com",
      status: 1,
      createTime: time(6 - i),
    }),
  );
  const products = catalog.map(([icon, title, price, categoryId, note], i) => ({
    id: i + 1,
    icon,
    title,
    price,
    categoryId,
    originalPrice: Math.round(price * 1.8),
    userId: 2 + (i % 3),
    description:
      note +
      [
        " 可在图书馆南门面交。",
        " 工作日傍晚可在一食堂门口取。",
        " 欢迎在东区操场看实物。",
      ][i % 3],
    condition: ["几乎全新", "轻微使用痕迹", "全新"][i % 3],
    viewCount: 23 + i * 7,
    status: i >= 14 ? "SOLD" : "SELLING",
    createTime: time(Math.floor(i / 3)),
  }));
  products[5].userId = products[16].userId = 1;
  products[15].userId = 2;
  products.unshift({
    id: 18,
    icon: "💻",
    title: "MacBook Air M2",
    price: 3699,
    categoryId: 1,
    originalPrice: 7999,
    userId: 3,
    description: "13 英寸，8GB + 256GB，附原装充电器。可在图书馆南门验机。",
    condition: "几乎全新",
    viewCount: 47,
    status: "SELLING",
    createTime: time(),
  });
  const transactions = ["PENDING", "COMPLETED", "COMPLETED"].map(
    (status, i) => ({
      id: i + 1,
      productId: 15 + i,
      snapshot: { ...products[15 + i] },
      sellerId: products[15 + i].userId,
      buyerId: i === 2 ? 3 : 1,
      status,
      createTime: time(i === 0 ? 0 : i + 1),
      updateTime: time(i),
    }),
  );
  const featured = [18, 6, 8, 7];
  products.sort(
    (a, b) =>
      (featured.indexOf(a.id) + 1 || 99) - (featured.indexOf(b.id) + 1 || 99),
  );
  return {
    next: 100,
    users,
    categories,
    products,
    transactions,
    credentials: {},
    photos: {},
    favorites: [
      { userId: 1, productId: 2 },
      { userId: 1, productId: 4 },
    ],
    ratings: [
      {
        id: 1,
        transactionId: 2,
        productId: 16,
        sellerId: 2,
        score: 5,
        content: "交接准时，笔记很有帮助。",
      },
    ],
    reports: [
      {
        id: 1,
        userId: 3,
        productId: 5,
        reason: "信息不实",
        description: "请核对相机的电池数量。",
        status: "PENDING",
        createTime: time(1),
      },
    ],
    comments: [
      {
        id: 1,
        productId: 1,
        userId: 1,
        content: "可以试戴吗？",
        createTime: time(1),
      },
      {
        id: 2,
        parentId: 1,
        productId: 1,
        userId: 2,
        content: "可以的，下午四点在图书馆见。",
        createTime: time(),
      },
    ],
    chats: [
      {
        id: 1,
        members: [1, 2],
        messages: [
          { id: 1, senderId: 1, content: "耳机还在吗？", createTime: time(1) },
          {
            id: 2,
            senderId: 2,
            content: "还在，今天可以带来试戴。",
            createTime: time(),
          },
        ],
      },
    ],
  };
}
