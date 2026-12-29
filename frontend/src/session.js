export const demo = import.meta.env.MODE === "demo";
export const tokenKey = demo ? "campus.demo.token" : "token";
export const userKey = demo ? "campus.demo.user" : "userInfo";
export const dataKey = "campus.demo.v1";
