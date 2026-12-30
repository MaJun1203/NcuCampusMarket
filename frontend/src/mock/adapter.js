import { dataKey, tokenKey } from "../session";
import { seed, time } from "./seed";
import { imageUrl, imageKeys, compress } from "./images";

import { expireOrders, nowSeconds, reservationWindow } from "./orderExpiry";

let wakeup;
function scheduleExpiry(db) {
  clearTimeout(wakeup);
  const deadlines = db.transactions
    .filter(
      (t) => t.status === "PENDING" && t.reservationDeadline > nowSeconds(),
    )
    .map((t) => t.reservationDeadline);
  if (!deadlines.length) return;
  wakeup = setTimeout(
    () => {
      const stored = localStorage.getItem(dataKey);
      if (!stored) return;
      const latest = JSON.parse(stored);
      if (expireOrders(latest, nowSeconds(), time()))
        localStorage.setItem(dataKey, JSON.stringify(latest));
      scheduleExpiry(latest);
    },
    Math.max(0, Math.min(...deadlines) * 1000 - Date.now() + 50),
  );
}

const find = (rows, id) => rows.find((r) => r.id === Number(id));
function requireRow(row, message = "记录不存在") {
  if (!row) throw new Error(message);
  return row;
}
function remove(rows, row) {
  rows.splice(rows.indexOf(requireRow(row)), 1);
}

async function digest(value) {
  const bytes = await crypto.subtle.digest(
    "SHA-256",
    new TextEncoder().encode(value),
  );
  return Array.from(new Uint8Array(bytes)).join("-");
}

export default async function adapter(config) {
  const url = new URL(config.url, location.origin);
  const path = url.pathname.slice(1);
  const params = { ...Object.fromEntries(url.searchParams), ...config.params };
  const body =
    typeof config.data === "string" ? JSON.parse(config.data) : config.data;
  const response = { config, status: 200, statusText: "OK", headers: {} };
  try {
    const photo =
      path === "file/upload" ? await compress(body.get("file")) : null;
    const password = body?.password ?? body?.oldPassword;
    const hash = password ? await digest(password) : null;
    const nextHash = body?.newPassword ? await digest(body.newPassword) : null;
    const stored = localStorage.getItem(dataKey);
    const db = stored ? JSON.parse(stored) : seed();
    if (expireOrders(db, nowSeconds(), time()))
      localStorage.setItem(dataKey, JSON.stringify(db));
    const data = route(
      db,
      path,
      config.method,
      params,
      body,
      photo,
      hash,
      nextHash,
    );
    if (!stored || config.method !== "get" || /^product\/\d+$/.test(path))
      localStorage.setItem(dataKey, JSON.stringify(db));
    scheduleExpiry(db);
    return { ...response, data: { code: 200, data } };
  } catch (e) {
    return {
      ...response,
      data: {
        code: 400,
        message:
          e.name === "QuotaExceededError"
            ? "演示存储已满，请重置数据或选择更小的图片"
            : e.message,
      },
    };
  }
}

function route(db, path, method, q, b, photo, hash, nextHash) {
  const [group, action, part] = path.split("/");
  const id = Number(action);
  const uid = Number(localStorage.getItem(tokenKey)?.split(":")[1]);
  const { users, products, categories, transactions, ratings, reports, chats } =
    db;
  const me = find(users, uid);
  const now = time();
  const create = (rows, fields) => {
    const row = { ...fields, id: db.next++, createTime: now };
    rows.unshift(row);
    return row;
  };
  const validPassword = (u) =>
    db.credentials[u.id]
      ? hash === db.credentials[u.id]
      : (b.password ?? b.oldPassword) ===
        (u.role === "ADMIN" ? "admin123" : "demo123");
  function contacts(owner) {
    const phone = b.phone?.trim() ?? owner?.phone;
    const email = (b.email ?? owner?.email)?.trim().toLowerCase() || null;
    if (!owner || b.phone != null)
      requireRow(/^1[3-9][0-9]{9}$/.test(phone), "手机号格式不正确");
    requireRow(
      !phone || !users.some((u) => u !== owner && u.phone === phone),
      "该手机号已被使用",
    );
    requireRow(
      !email ||
        !users.some(
          (u) => u !== owner && u.email?.trim().toLowerCase() === email,
        ),
      "该联系邮箱已被使用",
    );
    return { phone, email };
  }
  if (path === "user/login") {
    const user =
      users.find((u) => u.phone === b.account) ??
      users.find((u) => u.username === b.account);
    requireRow(
      user?.status && validPassword(user),
      "演示账号或密码错误，或账号已禁用",
    );
    return { token: "demo:" + user.id, userInfo: user };
  }
  if (path === "user/register") {
    const { phone, email } = contacts();
    const user = create(users, {
      phone,
      email,
      username: users.some((u) => u.username === "u_" + phone)
        ? "u_" + crypto.randomUUID()
        : "u_" + phone,
      nickname: "同学" + phone.slice(-4),
      role: "USER",
      status: 1,
    });
    db.credentials[user.id] = hash;
    return user;
  }
  const page = (rows) => {
    const size = Number(q.pageSize) || 10,
      start = ((Number(q.page) || 1) - 1) * size;
    return { total: rows.length, records: rows.slice(start, start + size) };
  };
  const matches = (...fields) =>
    fields
      .join(" ")
      .toLowerCase()
      .includes((q.keyword || "").trim().toLowerCase());
  const nickname = (id) => find(users, id)?.nickname || "已注销用户";
  const favorite = (productId) =>
    db.favorites.find((f) => f.userId === uid && f.productId === productId);
  const publicUser = ({
    id,
    nickname,
    avatar,
    createTime,
    campusVerified,
  }) => ({
    campusVerified,
    id,
    nickname,
    avatar,
    createTime,
  });
  function editable(id) {
    requireRow(
      !transactions.some(
        (t) =>
          t.productId === id &&
          ["PENDING", "ACCEPTED", "RECEIVED", "PAID"].includes(t.status),
      ),
      "商品有进行中的交易，暂不能修改",
    );
  }
  const listing = (p) => ({
    ...p,
    seller: publicUser(
      find(users, p.userId) || {
        id: p.userId,
        nickname: nickname(p.userId),
      },
    ),
    sellerNickname: nickname(p.userId),
    categoryName: find(categories, p.categoryId)?.name || "其他",
    favorited: !!favorite(p.id),
    images: (p.photos ?? [p.icon]).map((k) => imageUrl(k, db.photos)).join(","),
  });
  if (path === "category/list")
    return [...categories].sort((a, b) => a.sort - b.sort);
  if (path === "user/profile/public")
    return publicUser(requireRow(find(users, q.id)));
  if (path === "product/list" || action === "sold-by-seller") {
    const seller = Number(part || q.userId);
    if (action === "sold-by-seller")
      return page(
        transactions
          .filter((t) => t.sellerId === seller && t.status === "COMPLETED")
          .map((t) =>
            listing({
              ...(t.snapshot || find(products, t.productId)),
              price: t.snapshot?.price ?? null,
              status: "SOLD",
            }),
          ),
      );
    return page(
      products
        .filter(
          (p) =>
            p.status === (part ? "SOLD" : "SELLING") &&
            (!seller || p.userId === seller) &&
            (!q.categoryId || p.categoryId === Number(q.categoryId)) &&
            matches(p.title, p.description),
        )
        .map(listing),
    );
  }
  if (group === "product" && id && method === "get") {
    const p = requireRow(find(products, id));
    requireRow(
      p.status !== "BLOCKED" || p.userId === uid || me?.role === "ADMIN",
      "商品已被管理员下架",
    );
    p.viewCount++;
    return listing(p);
  }
  if (group === "message" && method === "get") {
    return page(
      db.comments
        .filter((c) => c.productId === id)
        .map((c) => ({
          ...c,
          userNickname: nickname(c.userId),
          seller: c.userId === find(products, id)?.userId,
        })),
    );
  }
  if (path.startsWith("rating/seller/")) {
    const detailRatings = ratings.filter((r) => r.sellerId === Number(part)),
      count = detailRatings.length;
    return {
      detailRatings,
      count,
      avgScore: count
        ? +(detailRatings.reduce((sum, r) => sum + r.score, 0) / count).toFixed(
            1,
          )
        : 0,
    };
  }
  if (group === "ai") return assistant(action, q, db);
  requireRow(me?.status, "请先登录有效演示账号");
  if (path === "user/campus/send" || path === "user/campus/bind") {
    const email = b.email.trim().toLowerCase();
    requireRow(
      email.length <= 75 &&
        /^[a-z0-9_-]+(?:\.[a-z0-9_-]+)*@ncu\.edu\.cn$/.test(email),
      "请输入有效的校园邮箱",
    );
    requireRow(!me.campusVerified, "已绑定校园邮箱");
    db.campusCodes ??= {};
    db.campusEmails ??= {};
    const previous = db.campusCodes[uid];
    if (path === "user/campus/send") {
      requireRow(
        !previous || Date.now() - previous.time >= 60000,
        "请在上次发送 60 秒后重试",
      );
      const code = String(Math.floor(100000 + Math.random() * 900000));
      db.campusCodes[uid] = { email, code, time: Date.now(), left: 5 };
      return { demoCode: code };
    }
    requireRow(
      previous && Date.now() - previous.time < 300000 && previous.left > 0,
      "验证码已失效，请重新获取",
    );
    if (previous.email !== email || previous.code !== b.code) {
      previous.left--;
      localStorage.setItem(dataKey, JSON.stringify(db));
      throw new Error("邮箱或验证码不正确");
    }
    requireRow(
      !Object.values(db.campusEmails).includes(email),
      "该校园邮箱已经绑定",
    );
    delete db.campusCodes[uid];
    db.campusEmails[uid] = email;
    me.campusVerified = true;
    return true;
  }
  if (
    path === "product/publish" ||
    path === "transaction/create" ||
    (group === "product" && part === "status" && q.status === "SELLING")
  ) {
    requireRow(me.campusVerified, "请先验证并绑定校园邮箱");
  }
  if (path === "user/profile") {
    if (method === "put") {
      Object.assign(me, contacts(me), { nickname: b.nickname ?? me.nickname });
    }
    return me;
  }
  if (path === "user/password") {
    requireRow(validPassword(me), "原密码错误");
    db.credentials[uid] = nextHash;
    return true;
  }
  if (path === "file/upload") {
    const key = "photo:" + db.next++;
    db.photos[key] = photo;
    return imageUrl(key, db.photos);
  }
  if (path === "product/my")
    return page(products.filter((p) => p.userId === uid).map(listing));
  if (group === "product") {
    if (action === "publish")
      return create(products, {
        ...b,
        images: undefined,
        photos: imageKeys(b.images),
        userId: uid,
        status: "SELLING",
        viewCount: 0,
      });
    const p = requireRow(find(products, id));
    requireRow(p.userId === uid, "只能管理自己的商品");
    requireRow(p.status !== "BLOCKED", "商品已被管理员下架");
    editable(p.id);
    if (method === "delete") return remove(products, p);
    if (part === "status") {
      requireRow(
        ["SELLING", "SOLD", "TAKEN_DOWN"].includes(q.status),
        "商品状态无效",
      );
      return (p.status = q.status);
    }
    return Object.assign(p, b, {
      id: p.id,
      userId: uid,
      status: p.status,
      images: undefined,
      photos: imageKeys(b.images),
    });
  }
  if (path === "favorite/list")
    return page(products.filter((p) => favorite(p.id)).map(listing));
  if (group === "favorite") {
    if (method === "delete") return remove(db.favorites, favorite(id));
    const productId = Number(q.productId);
    if (!favorite(productId)) db.favorites.unshift({ productId, userId: uid });
    return true;
  }
  if (group === "message") {
    if (method === "delete") return remove(db.comments, find(db.comments, id));
    return create(db.comments, {
      ...q,
      productId: Number(q.productId),
      userId: uid,
    });
  }
  if (path === "report")
    return create(reports, { ...b, userId: uid, status: "PENDING" });
  if (group === "transaction") {
    const mine = transactions.filter((t) =>
      [t.buyerId, t.sellerId].includes(uid),
    );
    if (action === "list")
      return page(
        mine.map((t) => {
          const product = listing(
            t.snapshot ||
              find(products, t.productId) || { title: "已删除商品" },
          );
          return {
            ...t,
            productTitle: product.title,
            productImages: product.images,
            productPrice: t.snapshot?.price ?? null,
          };
        }),
      );
    if (action === "create") {
      const p = requireRow(find(products, q.productId));
      requireRow(p.status === "SELLING" && p.userId !== uid, "该商品无法预约");
      editable(p.id);
      p.status = "RESERVED";
      return create(transactions, {
        snapshot: { ...p },
        productId: p.id,
        buyerId: uid,
        sellerId: p.userId,
        status: "PENDING",
        reservationDeadline: nowSeconds() + reservationWindow,
        updateTime: now,
      });
    }
    const t = requireRow(find(mine, id));
    const p = listing(
      t.snapshot || find(products, t.productId) || { title: "已删除商品" },
    );
    requireRow(part === "status" || method === "get", "无效的预约操作");
    if (part === "status") {
      const seller = t.sellerId === uid,
        pending = t.status === "PENDING";
      const product = requireRow(find(products, t.productId));
      requireRow(
        ["RESERVED", "BLOCKED"].includes(product.status),
        "商品状态已变化",
      );
      const valid = {
        ACCEPTED: seller && pending,
        CANCELLED: pending || t.status === "ACCEPTED",
        RECEIVED: seller && ["ACCEPTED", "PAID"].includes(t.status),
        COMPLETED: !seller && t.status === "RECEIVED",
      };
      requireRow(valid[q.status] === true, "预约状态或操作人不正确");
      if (q.status === "ACCEPTED") {
        requireRow(
          b?.meetupAt > nowSeconds() &&
            b.meetupPlace?.trim() &&
            b.meetupPlace.length <= 120,
          "请填写未来的面交时间和地点",
        );
        t.meetupAt = b.meetupAt;
        t.meetupPlace = b.meetupPlace.trim();
      }
      if (q.status === "CANCELLED") {
        t.cancelReason = seller && pending ? "REJECTED" : "MANUAL";
        if (product.status !== "BLOCKED") product.status = "SELLING";
      }
      if (q.status === "COMPLETED" && product.status !== "BLOCKED")
        product.status = "SOLD";
      return Object.assign(t, { status: q.status, updateTime: now });
    }
    const rating = ratings.find((r) => r.transactionId === t.id);
    return {
      ...t,
      myRole: t.buyerId === uid ? "买家" : "卖家",
      productTitle: p.title,
      productImages: p.images,
      productCategoryName: p.categoryName,
      productCondition: p.condition,
      productPrice: t.snapshot?.price ?? null,
      productOriginalPrice: p.originalPrice,
      productDescription: p.description,
      sellerNickname: p.sellerNickname,
      myRating: rating?.score,
      myRatingId: rating?.id,
      myRatingContent: rating?.content,
    };
  }
  if (group === "rating") {
    requireRow(
      Number.isInteger(b.score) && b.score >= 1 && b.score <= 5,
      "评分必须在 1 到 5 分之间",
    );
    const previous = id ? requireRow(find(ratings, id)) : null;
    const t = requireRow(
      find(transactions, previous?.transactionId ?? b.transactionId),
    );
    requireRow(
      t.buyerId === uid && t.status === "COMPLETED",
      "只有买家可以评价已完成的订单",
    );
    const fields = { score: b.score, content: b.content };
    if (previous) return Object.assign(previous, fields);
    requireRow(
      !ratings.some((r) => r.transactionId === t.id),
      "已评价过此交易",
    );
    return create(ratings, {
      ...fields,
      transactionId: t.id,
      sellerId: t.sellerId,
      userId: uid,
      productId: t.productId,
    });
  }
  if (group === "chat") {
    const mine = chats.filter((c) => c.members.includes(uid));
    const summaries = mine.map((c) => {
      const last = c.messages.at(-1);
      return {
        id: c.id,
        otherNickname: nickname(c.members.find((i) => i !== uid)),
        lastMessage: last?.content,
        lastTime: last?.createTime,
        unread: c.messages.filter((m) => m.senderId !== uid && !m.read).length,
      };
    });
    if (action === "conversations") return summaries;
    if (action === "unread")
      return {
        total: summaries.reduce((n, c) => n + c.unread, 0),
        reservations: transactions.filter(
          (t) =>
            (t.sellerId === uid && ["PENDING", "PAID"].includes(t.status)) ||
            (t.buyerId === uid && t.status === "RECEIVED") ||
            ([t.sellerId, t.buyerId].includes(uid) &&
              t.status === "ACCEPTED" &&
              t.meetupAt <= nowSeconds()),
        ).length,
      };
    if (action === "conversation") {
      let other = Number(b.sellerId);
      if (b.transactionId) {
        const order = requireRow(find(transactions, b.transactionId));
        requireRow(
          [order.buyerId, order.sellerId].includes(uid),
          "无权联系该预约的交易方",
        );
        other = order.buyerId === uid ? order.sellerId : order.buyerId;
      }
      const chat =
        mine.find((c) => c.members.includes(other)) ||
        create(chats, { members: [uid, other], messages: [] });
      return { conversationId: chat.id };
    }
    const chat = requireRow(find(mine, part || q.conversationId));
    if (action === "read") {
      chat.messages.forEach((m) => {
        if (m.senderId !== uid) m.read = true;
      });
      return true;
    }
    if (action === "messages") return page(chat.messages);
    if (action === "send") {
      chat.messages.push({
        id: db.next++,
        senderId: uid,
        content: q.content,
        createTime: now,
      });
      remove(chats, chat);
      chats.unshift(chat);
      return true;
    }
  }
  if (group === "admin" && me.role === "ADMIN") {
    if (action === "dashboard") return dashboard(db);
    const rows = { users, products, transactions, reports, categories }[action];
    if (method === "get")
      return page(
        (action === "products" ? rows.map(listing) : rows).filter(
          (r) =>
            (!q.status || r.status === q.status) &&
            (!part || r.status === part.toUpperCase()) &&
            matches(
              r.title,
              r.username,
              r.nickname,
              r.phone,
              r.id,
              r.productId,
            ),
        ),
      );
    if (method === "post" && action === "categories")
      return create(categories, b);
    const row = requireRow(find(rows, part));
    requireRow(action !== "transactions", "订单仅供查看");
    if (action === "reports") {
      requireRow(row.status === "PENDING", "该举报已处理");
      requireRow(
        ["RESOLVED", "DISMISSED"].includes(q.status),
        "无效的举报处理结果",
      );
      if (q.status === "RESOLVED")
        requireRow(find(products, row.productId), "商品不存在").status =
          "BLOCKED";
      return (row.status = q.status);
    }
    if (action === "products") {
      if (["BLOCKED", "TAKEN_DOWN"].includes(q.status))
        return (row.status = "BLOCKED");
      editable(row.id);
      if (method !== "delete") {
        requireRow(
          q.status === "UNBLOCK" && row.status === "BLOCKED",
          "无效的商品操作",
        );
        return (row.status = "TAKEN_DOWN");
      }
    }
    if (method === "delete") return remove(rows, row);
    if (action === "categories") return Object.assign(row, b);
    row.status = action === "users" ? 1 - row.status : q.status;
    return row;
  }
  throw new Error("未模拟接口：" + path);
}

function dashboard({ users, products, transactions, reports }) {
  return {
    userCount: users.length,
    productCount: products.length,
    sellingCount: products.filter((p) => p.status === "SELLING").length,
    soldCount: products.filter((p) => p.status === "SOLD").length,
    transactionCount: transactions.length,
    pendingReportCount: reports.filter((r) => r.status === "PENDING").length,
    dailyStats: Array.from({ length: 7 }, (_, i) => {
      const date = time(6 - i).slice(0, 10);
      const count = (rows) =>
        rows.filter((r) => r.createTime.startsWith(date)).length;
      return {
        date,
        newUsers: count(users),
        newProducts: count(products),
        newTransactions: count(transactions),
      };
    }),
  };
}

function assistant(action, q, db) {
  const risky = /定金|先款|转账|押金/.test(q.title + q.description);
  switch (action) {
    case "customer-service":
      return {
        answer: /发布/.test(q.question)
          ? "点击顶部「发布商品」，填写成色、售价与面交地点后提交。"
          : /收藏/.test(q.question)
            ? "在商品详情点击「收藏」，再从头像菜单打开「我的收藏」。"
            : "在商品页预约购买，双方在「我的交易」中联系，卖家接受预约并填写面交安排。线下交接后卖家确认收款，买家确认收货。",
      };
    case "risk-check":
      return {
        riskLevel: risky ? "高风险" : "低风险",
        suggestion: risky
          ? "含预付款相关描述，请勿提前转账。"
          : "建议在校内公共场所验货后交易。",
      };
    case "generate-title":
      return {
        title: (q.category || "校园闲置") + " · " + q.description.slice(0, 20),
      };
    case "optimize-description":
      return {
        description:
          q.description +
          "。成色：" +
          (q.condition || "见实物") +
          "，支持校内当面验货，时间地点可私聊。",
      };
    case "price-suggestion": {
      const key = (s) => (s || "").replace(/[ _　-]+/g, "").toLowerCase();
      const now = Date.now(),
        recent = (t) => now - Date.parse(t.replace(" ", "T")) <= 90 * 86400000;
      const matchesProduct = (p) =>
        key(q.title).length >= 2 &&
        key(p.title) === key(q.title) &&
        p.id !== Number(q.excludeId) &&
        find(db.categories, p.categoryId)?.name === q.category &&
        p.condition === q.condition;
      const rows = db.products.filter(matchesProduct);
      const samples = {
        campus: rows
          .filter((p) => p.status === "SELLING" && recent(p.createTime))
          .map((p) => p.price),
        completed: db.transactions
          .filter(
            (t) =>
              t.status === "COMPLETED" &&
              t.snapshot &&
              recent(t.updateTime || t.createTime) &&
              matchesProduct(t.snapshot),
          )
          .map((t) => t.snapshot.price),
      };
      const amount = Number(q.originalPrice) || 0;
      const condition =
        { 全新: 1, 几乎全新: 0.85, 轻微使用痕迹: 0.7, 明显使用痕迹: 0.5 }[
          q.condition
        ] || 0.3;
      const category = /电子|数码/.test(q.category)
        ? 0.9
        : /教材|书籍/.test(q.category)
          ? 0.7
          : /体育|运动/.test(q.category)
            ? 0.85
            : /生活/.test(q.category)
              ? 0.8
              : 1;
      const factor =
        amount > 5000 ? 0.85 : amount > 2000 ? 0.9 : amount > 500 ? 0.95 : 1;
      return {
        suggestedPrice:
          Math.round(amount * condition * category * factor * 100) / 100,
        samples,
      };
    }
  }
}
