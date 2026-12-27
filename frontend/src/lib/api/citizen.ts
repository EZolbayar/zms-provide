import { request, simulate } from "./client";
import { usingDummyData } from "./config";
import type { RecentCustomerChange, RecentUploadItem, UploadResult } from "./types";

/** GET /api/send-data - шинэ зээл, хаагдсан зээл, эргэн төлөлтийг нэг дуудалтаар. ApiController#getRecentChanges */
export function getRecentChanges(): Promise<RecentCustomerChange[]> {
    if (usingDummyData) {
        return simulate([
            { changeType: "NEW_LOAN", accountId: "47000011", clientId: "00150", customerName: "БАТ-ЭРДЭНЭ", regnum: "УБ90051234", civilId: "888954521912", phone: "99112233", balance: 28450000 },
            { changeType: "CLOSED_LOAN", accountId: "46000232", clientId: "00151", customerName: "СОЁЛМАА", regnum: "УБ91103054", phone: "99223344", balance: 0 },
            { changeType: "REPAYMENT", accountId: "46000219", clientId: "00152", customerName: "ЭНХЖАРГАЛ", regnum: "УБ95061006", phone: "99334455", balance: 2662982 },
        ]);
    }
    return request<RecentCustomerChange[]>("/send-data");
}

/** POST /api/send-data/upload - сонгосон мөрүүдийг ЗМС рүү илгээнэ. ApiController#uploadRecentChanges */
export function uploadRecentChanges(items: RecentUploadItem[], userId?: string): Promise<UploadResult[]> {
    if (usingDummyData) {
        return simulate(items.map(() => ({ success: true, action: "add" })));
    }
    return request<UploadResult[]>("/send-data/upload", {
        method: "POST",
        headers: userId ? { "X-User-Id": userId } : undefined,
        body: JSON.stringify(items),
    });
}

/** POST /api/send-data - харилцагчийн дугаараар гараар татах. ApiController#getLoansForClients */
export function getLoansForClients(clientIds: string[]): Promise<RecentCustomerChange[]> {
    return usingDummyData
        ? simulate(clientIds.map((clientId) => ({ changeType: "NEW_LOAN" as const, accountId: `LN-${clientId}`, clientId, customerName: "БАТ-ЭРДЭНЭ", regnum: "УБ90051234", phone: "99112233", balance: 28450000 })))
        : request<RecentCustomerChange[]>("/send-data", { method: "POST", body: JSON.stringify(clientIds) });
}
