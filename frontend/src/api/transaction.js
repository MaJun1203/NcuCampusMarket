import request from "./request";
export const createTransaction = (productId) =>
  request.post("/transaction/create", null, { params: { productId } });
export const updateTransactionStatus = (id, status, meetup = null) =>
  request.put("/transaction/" + id + "/status", meetup, { params: { status } });
export const getMyTransactions = (params) =>
  request.get("/transaction/list", { params });
export const getTransactionDetail = (id) => request.get("/transaction/" + id);
