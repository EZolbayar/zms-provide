// Types below mirror the backend DTOs in com.example.terguun.dto / dto.sain so the frontend
// stays a 1:1 fit with com.example.terguun.conttoller.ApiController.

/** com.example.terguun.dto.HttpResponse */
export type ApiResponse<T> = {
    status: number;
    data: T;
    errorCode?: string;
    errorMessage?: string;
    errorFields?: Record<string, string>;
};

/** com.example.terguun.dto.Login.Request */
export type LoginRequest = {
    userId: string;
    password: string;
};

/** com.example.terguun.dto.Login.Response */
export type LoginResponse = {
    userId: string;
    userName: string;
    timeLoggedIn: string;
    isAdmin: boolean;
};

/** com.example.terguun.dto.AccountDto (fields relevant to the admin UI) */
export type Account = {
    accountId: string;
    branchId?: string;
    clientId: string;
    productId: string;
    accountType: string;
    accountStatus: string;
    balance: number;
    interestRate?: number;
    term?: number;
    openDate: string;
    matureDate?: string;
    contractId?: string;
};

/** com.example.terguun.service.CustomerService CLIENT_TYPE_* утгууд (TBCLIENTS.ClientType bit-тэй ижил) */
export const CLIENT_TYPE_CITIZEN = "1"; // Монгол улсын иргэн
export const CLIENT_TYPE_LEGAL_ENTITY = "0"; // Хуулийн этгээд

/** com.example.terguun.dto.CustomerDto - TBCUSTOMERS хүснэгтийн бүртгэл */
export type Customer = {
    /** TBCLIENTS.ClientID-тэй ижил тэг-падтай тоон текст, ж: "00993" */
    customerId: string;
    branchId?: string;
    clientType?: string;
    clientName?: string;
    directorName?: string;
    familyName?: string;
    firstName?: string;
    pinId?: string;
    nationalId?: string;
    orgPinId?: string;
    birthDate?: string;
    address1?: string;
    address2?: string;
    phone1?: string;
    phone2?: string;
    mobile?: string;
    fax?: string;
    email?: string;
    isStaff?: boolean;
    isShareHolder?: boolean;
    reminder?: string;
    civilId?: string;
    aimagCityName?: string;
    aimagCityCode?: string;
    soumDistrictName?: string;
    soumDistrictCode?: string;
    bagKhorooName?: string;
    bagKhorooCode?: string;
    streetName?: string;
    createdOn?: string;
    createdBy?: string;
    modifiedOn?: string;
    modifiedBy?: string;
};

/** POST /api/customers-д илгээх бие. Сервер дээр customerId болон аудитын талбарууд бөглөгдөнө. */
export type CustomerRegistration = Omit<Customer, "customerId" | "createdOn" | "createdBy" | "modifiedOn" | "modifiedBy">;

/** com.example.terguun.dto.sain.CitizenUploadResponse */
export type UploadResult = {
    success: boolean;
    errors?: string[];
    action?: string;
};

/** com.example.terguun.dto.RecentCustomerData.ChangeType */
export type ChangeType = "NEW_LOAN" | "CLOSED_LOAN" | "REPAYMENT";

/**
 * com.example.terguun.dto.RecentCustomerData - жагсаалтын нэг мөр (хураангуй).
 * ЗМС рүү илгээх бүтэн payload нь энд ирэхгүй, илгээх үед сервер дээр угсрагдана.
 */
export type RecentCustomerChange = {
    changeType: ChangeType;
    accountId?: string;
    clientId?: string;
    customerName?: string;
    regnum?: string;
    civilId?: string;
    phone?: string;
    balance?: number;
};

/** com.example.terguun.dto.RecentUploadItem - илгээхээр сонгосон мөр */
export type RecentUploadItem = {
    clientId?: string;
    accountId?: string;
    changeType?: ChangeType;
};

/** Жагсаалтад харагдах өөрчлөлтийн төрлийн нэрс */
export const CHANGE_TYPE_LABELS: Record<ChangeType, string> = {
    NEW_LOAN: "Шинэ зээл",
    CLOSED_LOAN: "Зээл хаах",
    REPAYMENT: "Эргэн төлөлт",
};

/** com.example.terguun.model.AddressMapping - хаягийн лавлах (аймаг/хот → сум/дүүрэг) */
export type AddressMapping = {
    cityCode?: string;
    cityCodeXyp?: string;
    cityName?: string;
    districtCode: string;
    districtCodeXyp?: string;
    districtName?: string;
    bagkhorooCode?: string;
    bagkhorooCodeXyp?: string;
    bagkhorooName?: string;
};

/** com.example.terguun.dto.UploadLogDto - ЗМС рүү илгээсэн түүхийн нэг мөр (TBSAINUPLOADLOG) */
export type UploadLog = {
    logId: number;
    uploadedOn?: string;
    uploadedBy?: string;
    clientId?: string;
    customerName?: string;
    accountId?: string;
    changeType?: ChangeType;
    customerType?: string;
    endpoint?: string;
    patchNumber?: string;
    success?: boolean;
    errorMessage?: string;
};
