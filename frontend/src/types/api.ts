
export type DecimalValue = number | string;

export interface ProductRequest {
    name: string;
    price: DecimalValue;
    availableStock: number;
}

export interface ProductResponse {
    id: number;
    name: string;
    price: DecimalValue;
    availableStock: number;
    createdAt: string;
}

export interface SpringPage<T> {
    content: T[];
    pageable: {
        pageNumber: number;
        pageSize: number;
        offset: number;
        paged: boolean;
        unpaged: boolean;
    };
    totalElements: number;
    totalPages: number;
    number: number;
    size: number;
    numberOfElements: number;
    first: boolean;
    last: boolean;
    empty: boolean;
}

export interface ReservationRequest {
    productId: number;
    quantity: number;
}

export type ReservationStatus = string;

export interface ReservationResponse {
    reservationId: string;
    productId: number;
    quantity: number;
    status: ReservationStatus;
    expiresAt: string;
    orderId: number | null;
}

export interface OrderRequest {
    productId: number;
    quantity: number;
}

export type OrderStatus = string;

export interface OrderResponse {
    orderId: number;
    productId: number;
    productName: string;
    quantity: number;
    unitPrice: DecimalValue;
    totalAmount: DecimalValue;
    status: OrderStatus;
    createdAt: string;
}

export interface InventoryReconciliationResponse {
    productId: number;
    postgresStock: number;
    activeReservedQuantity: number;
    expectedRedisStock: number;
    actualRedisStock: number | null;
    difference: number | null;
    status: string;
    message: string;
}
