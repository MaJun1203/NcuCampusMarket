import request from "./request";

export const submitReport = (data) => request.post("/report", data);
export const getReportList = (params) => request.get("/admin/reports", { params });
export const handleReport = (id, status) =>
  request.put("/admin/reports/" + id + "/status", null, { params: { status } });
