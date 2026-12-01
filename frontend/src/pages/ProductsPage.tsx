
import { useState, type FormEvent } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
    CheckCircle2,
    Package,
    Pencil,
    Plus,
    RefreshCw,
    ShoppingCart,
    Trash2,
    Undo2,
    X,
} from "lucide-react";

import { productsApi } from "../api/productsApi";
import { reservationsApi } from "../api/reservationsApi";
import { getApiErrorMessage } from "../api/apiError";

import type {
    ProductRequest,
    ProductResponse,
    ReservationRequest,
    ReservationResponse,
    OrderResponse,
} from "../types/api";

function formatCurrency(value: number | string) {
    return new Intl.NumberFormat("en-IN", {
        style: "currency",
        currency: "INR",
        maximumFractionDigits: 2,
    }).format(Number(value));
}

function formatDate(value: string) {
    return new Date(value).toLocaleString("en-IN", {
        dateStyle: "medium",
        timeStyle: "short",
    });
}

interface ProductFormState {
    name: string;
    price: string;
    availableStock: string;
}

const emptyProductForm: ProductFormState = {
    name: "",
    price: "",
    availableStock: "0",
};

export default function ProductsPage() {
    const queryClient = useQueryClient();

    // --------------------------------------------------
    // PRODUCT FORM STATE
    // --------------------------------------------------

    const [showProductForm, setShowProductForm] = useState(false);

    const [editingProduct, setEditingProduct] =
        useState<ProductResponse | null>(null);

    const [productForm, setProductForm] =
        useState<ProductFormState>(emptyProductForm);

    const [productFormError, setProductFormError] = useState("");

    // --------------------------------------------------
    // RESERVATION FORM STATE
    // --------------------------------------------------

    const [reservationProduct, setReservationProduct] =
        useState<ProductResponse | null>(null);

    const [reservationQuantity, setReservationQuantity] = useState("1");

    const [reservation, setReservation] =
        useState<ReservationResponse | null>(null);

    const [confirmedOrder, setConfirmedOrder] =
        useState<OrderResponse | null>(null);

    const [pendingIdempotencyKey, setPendingIdempotencyKey] =
        useState<string | null>(null);

    const [pendingReservationRequest, setPendingReservationRequest] =
        useState<ReservationRequest | null>(null);

    const [reservationError, setReservationError] = useState("");

    const hasUnresolvedReservation =
        pendingIdempotencyKey !== null &&
        pendingReservationRequest !== null;

    // --------------------------------------------------
    // FETCH PRODUCTS
    // --------------------------------------------------

    const productsQuery = useQuery({
        queryKey: ["products", 0, 100],
        queryFn: () => productsApi.getAll({ page: 0, size: 100 }),
    });

    const products = productsQuery.data?.content ?? [];

    async function refreshProducts() {
        await queryClient.invalidateQueries({
            queryKey: ["products"],
        });
    }

    // --------------------------------------------------
    // PRODUCT MUTATIONS
    // --------------------------------------------------

    const createProductMutation = useMutation({
        mutationFn: (request: ProductRequest) =>
            productsApi.create(request),

        onSuccess: async () => {
            setShowProductForm(false);
            setEditingProduct(null);
            setProductForm(emptyProductForm);
            setProductFormError("");

            await refreshProducts();
        },
    });

    const updateProductMutation = useMutation({
        mutationFn: ({
                         id,
                         request,
                     }: {
            id: number;
            request: ProductRequest;
        }) => productsApi.update(id, request),

        onSuccess: async () => {
            setShowProductForm(false);
            setEditingProduct(null);
            setProductForm(emptyProductForm);
            setProductFormError("");

            await refreshProducts();
        },
    });

    const deleteProductMutation = useMutation({
        mutationFn: (id: number) => productsApi.delete(id),

        onSuccess: async () => {
            await refreshProducts();
        },
    });

    const isProductMutationPending =
        createProductMutation.isPending ||
        updateProductMutation.isPending ||
        deleteProductMutation.isPending;

    // --------------------------------------------------
    // RESERVATION MUTATION
    // --------------------------------------------------

    const createReservationMutation = useMutation({
        mutationFn: ({
                         request,
                         idempotencyKey,
                     }: {
            request: ReservationRequest;
            idempotencyKey: string;
        }) => reservationsApi.create(request, idempotencyKey),

        onSuccess: async (createdReservation) => {
            setReservation(createdReservation);
            setConfirmedOrder(null);
            setReservationError("");

            // A successful request completes this logical operation.
            // The next reservation must receive a new idempotency key.
            setPendingIdempotencyKey(null);
            setPendingReservationRequest(null);

            setReservationProduct(null);
            setReservationQuantity("1");

            await refreshProducts();

            await queryClient.invalidateQueries({
                queryKey: ["orders"],
            });
        },

        onError: (error) => {
            setReservationError(getApiErrorMessage(error));

            // Intentionally retain the original key and payload.
            // A retry must represent the exact same logical request.
        },
    });

    // --------------------------------------------------
    // CONFIRM RESERVATION
    // --------------------------------------------------

    const confirmReservationMutation = useMutation({
        mutationFn: (reservationId: string) =>
            reservationsApi.confirm(reservationId),

        onSuccess: async (order) => {
            setConfirmedOrder(order);
            setReservation(null);

            await refreshProducts();

            await queryClient.invalidateQueries({
                queryKey: ["orders"],
            });
        },
    });

    // --------------------------------------------------
    // RELEASE RESERVATION
    // --------------------------------------------------

    const releaseReservationMutation = useMutation({
        mutationFn: (reservationId: string) =>
            reservationsApi.release(reservationId),

        onSuccess: async (releasedReservation) => {
            setReservation(releasedReservation);

            await refreshProducts();
        },
    });

    // --------------------------------------------------
    // PRODUCT FORM HANDLERS
    // --------------------------------------------------

    function startCreateProduct() {
        setShowProductForm(true);
        setEditingProduct(null);
        setProductForm(emptyProductForm);
        setProductFormError("");

        createProductMutation.reset();
        updateProductMutation.reset();
        deleteProductMutation.reset();
    }

    function startEditProduct(product: ProductResponse) {
        setShowProductForm(true);
        setEditingProduct(product);

        setProductForm({
            name: product.name,
            price: String(product.price),
            availableStock: String(product.availableStock),
        });

        setProductFormError("");

        createProductMutation.reset();
        updateProductMutation.reset();
        deleteProductMutation.reset();
    }

    function cancelProductForm() {
        setShowProductForm(false);
        setEditingProduct(null);
        setProductForm(emptyProductForm);
        setProductFormError("");
    }

    function handleProductSubmit(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        setProductFormError("");

        const name = productForm.name.trim();
        const price = Number(productForm.price);
        const availableStock = Number(productForm.availableStock);

        if (!name || name.length > 150) {
            setProductFormError(
                "Product name is required and must not exceed 150 characters."
            );
            return;
        }

        if (!Number.isFinite(price) || price < 0.01) {
            setProductFormError("Price must be at least 0.01.");
            return;
        }

        if (
            !Number.isInteger(availableStock) ||
            availableStock < 0
        ) {
            setProductFormError(
                "Stock must be a non-negative whole number."
            );
            return;
        }

        const request: ProductRequest = {
            name,
            price,

            // Product updates must preserve the existing stock.
            availableStock: editingProduct
                ? editingProduct.availableStock
                : availableStock,
        };

        if (editingProduct) {
            updateProductMutation.mutate({
                id: editingProduct.id,
                request,
            });
        } else {
            createProductMutation.mutate(request);
        }
    }

    function handleDeleteProduct(product: ProductResponse) {
        const confirmed = window.confirm(
            `Delete "${product.name}" (Product #${product.id})?`
        );

        if (confirmed) {
            deleteProductMutation.reset();
            deleteProductMutation.mutate(product.id);
        }
    }

    // --------------------------------------------------
    // RESERVATION FORM HANDLERS
    // --------------------------------------------------

    function startReservation(product: ProductResponse) {
        if (hasUnresolvedReservation) {
            return;
        }

        setReservationProduct(product);
        setReservationQuantity("1");
        setReservationError("");

        setReservation(null);
        setConfirmedOrder(null);

        createReservationMutation.reset();
        confirmReservationMutation.reset();
        releaseReservationMutation.reset();
    }

    function handleReservationSubmit(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        setReservationError("");

        if (!reservationProduct) {
            setReservationError("Select a product first.");
            return;
        }

        const quantity = Number(reservationQuantity);

        if (!Number.isInteger(quantity) || quantity <= 0) {
            setReservationError(
                "Quantity must be a positive whole number."
            );
            return;
        }

        // A failed request can only be retried with its original payload.
        if (hasUnresolvedReservation) {
            setReservationError(
                "Retry the previous reservation before starting another one."
            );
            return;
        }

        const request: ReservationRequest = {
            productId: reservationProduct.id,
            quantity,
        };

        const idempotencyKey = crypto.randomUUID();

        setPendingIdempotencyKey(idempotencyKey);
        setPendingReservationRequest(request);

        createReservationMutation.mutate({
            request,
            idempotencyKey,
        });
    }

    function retryReservation() {
        if (
            !pendingIdempotencyKey ||
            !pendingReservationRequest ||
            createReservationMutation.isPending
        ) {
            return;
        }

        createReservationMutation.mutate({
            request: pendingReservationRequest,
            idempotencyKey: pendingIdempotencyKey,
        });
    }

    function closeReservationForm() {
        // Do not discard an ambiguous request.
        if (hasUnresolvedReservation) {
            return;
        }

        setReservationProduct(null);
        setReservationError("");
    }

    const isRetryingReservation =
        createReservationMutation.isError &&
        hasUnresolvedReservation;

    // --------------------------------------------------
    // UI
    // --------------------------------------------------

    return (
        <div className="page-stack">

            {/* PAGE HEADER */}

            <div className="page-intro">
                <div>
                    <p className="eyebrow">CATALOGUE MANAGEMENT</p>
                    <h2>Products</h2>
                    <p className="muted">
                        Manage products, stock visibility and reservation operations.
                    </p>
                </div>

                <button
                    className="primary-button"
                    type="button"
                    onClick={startCreateProduct}
                >
                    <Plus size={16} />
                    Add Product
                </button>
            </div>

            {/* PRODUCT MUTATION FEEDBACK */}

            {createProductMutation.isSuccess && (
                <div className="alert alert-success">
                    Product created successfully.
                </div>
            )}

            {updateProductMutation.isSuccess && (
                <div className="alert alert-success">
                    Product updated successfully.
                </div>
            )}

            {deleteProductMutation.isSuccess && (
                <div className="alert alert-success">
                    Product deleted successfully.
                </div>
            )}

            {(createProductMutation.isError ||
                updateProductMutation.isError ||
                deleteProductMutation.isError) && (
                <div className="alert alert-error">
                    {getApiErrorMessage(
                        createProductMutation.error ??
                        updateProductMutation.error ??
                        deleteProductMutation.error
                    )}
                </div>
            )}

            {/* PRODUCT FORM */}

            {showProductForm && (
                <section className="panel">
                    <div className="panel-heading">
                        <div>
                            <h3>
                                {editingProduct ? "Edit Product" : "Create Product"}
                            </h3>
                            <p>
                                {editingProduct
                                    ? `Updating product #${editingProduct.id}`
                                    : "Add a new product to your catalogue."}
                            </p>
                        </div>

                        <button
                            className="icon-button"
                            type="button"
                            aria-label="Close product form"
                            onClick={cancelProductForm}
                        >
                            <X size={17} />
                        </button>
                    </div>

                    <form
                        className="product-form"
                        onSubmit={handleProductSubmit}
                    >
                        <div className="form-grid">
                            <div className="form-field">
                                <label htmlFor="product-name">
                                    Product Name
                                </label>

                                <input
                                    id="product-name"
                                    type="text"
                                    maxLength={150}
                                    required
                                    value={productForm.name}
                                    onChange={(event) =>
                                        setProductForm((old) => ({
                                            ...old,
                                            name: event.target.value,
                                        }))
                                    }
                                    placeholder="e.g. Wireless Keyboard"
                                />
                            </div>

                            <div className="form-field">
                                <label htmlFor="product-price">
                                    Price (INR)
                                </label>

                                <input
                                    id="product-price"
                                    type="number"
                                    min="0.01"
                                    step="0.01"
                                    required
                                    value={productForm.price}
                                    onChange={(event) =>
                                        setProductForm((old) => ({
                                            ...old,
                                            price: event.target.value,
                                        }))
                                    }
                                    placeholder="999.00"
                                />
                            </div>

                            <div className="form-field">
                                <label htmlFor="product-stock">
                                    {editingProduct
                                        ? "Current Available Stock"
                                        : "Initial Stock"}
                                </label>

                                <input
                                    id="product-stock"
                                    type="number"
                                    min="0"
                                    step="1"
                                    required
                                    disabled={Boolean(editingProduct)}
                                    value={productForm.availableStock}
                                    onChange={(event) =>
                                        setProductForm((old) => ({
                                            ...old,
                                            availableStock: event.target.value,
                                        }))
                                    }
                                />

                                {editingProduct && (
                                    <span className="field-hint">
                                        Stock is managed by the inventory workflow
                                        and cannot be edited here.
                                    </span>
                                )}
                            </div>
                        </div>

                        {productFormError && (
                            <div className="alert alert-error">
                                {productFormError}
                            </div>
                        )}

                        <div className="form-actions">
                            <button
                                className="secondary-button"
                                type="button"
                                onClick={cancelProductForm}
                            >
                                Cancel
                            </button>

                            <button
                                className="primary-button"
                                type="submit"
                                disabled={isProductMutationPending}
                            >
                                {isProductMutationPending
                                    ? "Saving..."
                                    : editingProduct
                                        ? "Save Changes"
                                        : "Create Product"}
                            </button>
                        </div>
                    </form>
                </section>
            )}

            {/* PRODUCT SUMMARY */}

            <div className="stats-grid stats-grid-small">
                <article className="stat-card">
                    <div className="stat-card-top">
                        <span>Total Products</span>
                        <Package size={19} />
                    </div>

                    <strong className="stat-value">
                        {productsQuery.data?.totalElements ?? "..."}
                    </strong>

                    <span className="stat-description">
                        Total catalogue entries
                    </span>
                </article>

                <article className="stat-card">
                    <div className="stat-card-top">
                        <span>Loaded Products</span>
                        <Package size={19} />
                    </div>

                    <strong className="stat-value">
                        {products.length}
                    </strong>

                    <span className="stat-description">
                        Current page of results
                    </span>
                </article>
            </div>

            {/* PRODUCT CATALOGUE */}

            <section className="panel">
                <div className="panel-heading">
                    <div>
                        <h3>Product Catalogue</h3>
                        <p>
                            {productsQuery.data
                                ? `Showing ${products.length} of ${productsQuery.data.totalElements} products`
                                : "Loading product catalogue"}
                        </p>
                    </div>

                    <button
                        className="secondary-button"
                        type="button"
                        onClick={() => productsQuery.refetch()}
                        disabled={productsQuery.isFetching}
                    >
                        <RefreshCw size={15} />
                        Refresh
                    </button>
                </div>

                {productsQuery.isPending ? (
                    <div className="empty-state">
                        Loading products...
                    </div>
                ) : productsQuery.isError ? (
                    <div className="alert alert-error">
                        {getApiErrorMessage(productsQuery.error)}
                        <button onClick={() => productsQuery.refetch()}>
                            Retry
                        </button>
                    </div>
                ) : products.length === 0 ? (
                    <div className="empty-state">
                        No products found. Create your first product above.
                    </div>
                ) : (
                    <div className="table-wrapper">
                        <table>
                            <thead>
                            <tr>
                                <th>Product</th>
                                <th>ID</th>
                                <th>Price</th>
                                <th>Available Stock</th>
                                <th>Created At</th>
                                <th>Actions</th>
                            </tr>
                            </thead>

                            <tbody>
                            {products.map((product) => (
                                <tr key={product.id}>
                                    <td className="product-name">
                                        {product.name}
                                    </td>

                                    <td>#{product.id}</td>

                                    <td>
                                        {formatCurrency(product.price)}
                                    </td>

                                    <td>
                                            <span
                                                className={
                                                    product.availableStock < 5
                                                        ? "low-stock"
                                                        : ""
                                                }
                                            >
                                                {product.availableStock}
                                            </span>
                                    </td>

                                    <td>
                                        {new Date(
                                            product.createdAt
                                        ).toLocaleDateString("en-IN")}
                                    </td>

                                    <td>
                                        <div className="table-actions">
                                            <button
                                                className="table-action"
                                                type="button"
                                                title="Edit product"
                                                aria-label={`Edit ${product.name}`}
                                                onClick={() =>
                                                    startEditProduct(product)
                                                }
                                            >
                                                <Pencil size={15} />
                                            </button>

                                            <button
                                                className="table-action"
                                                type="button"
                                                title="Reserve stock"
                                                aria-label={`Reserve ${product.name}`}
                                                onClick={() =>
                                                    startReservation(product)
                                                }
                                                disabled={hasUnresolvedReservation}
                                            >
                                                <ShoppingCart size={15} />
                                            </button>

                                            <button
                                                className="table-action danger"
                                                type="button"
                                                title="Delete product"
                                                aria-label={`Delete ${product.name}`}
                                                onClick={() =>
                                                    handleDeleteProduct(product)
                                                }
                                                disabled={deleteProductMutation.isPending}
                                            >
                                                <Trash2 size={15} />
                                            </button>
                                        </div>
                                    </td>
                                </tr>
                            ))}
                            </tbody>
                        </table>
                    </div>
                )}
            </section>

            {/* RESERVATION CREATION */}

            {reservationProduct && (
                <section className="panel">
                    <div className="panel-heading">
                        <div>
                            <p className="eyebrow">INVENTORY WORKFLOW</p>
                            <h3>Create Reservation</h3>
                            <p>
                                Reserve inventory for {reservationProduct.name}
                                {" "}(#{reservationProduct.id}).
                            </p>
                        </div>

                        <button
                            className="icon-button"
                            type="button"
                            aria-label="Close reservation form"
                            onClick={closeReservationForm}
                            disabled={
                                createReservationMutation.isPending ||
                                hasUnresolvedReservation
                            }
                        >
                            <X size={17} />
                        </button>
                    </div>

                    <form
                        className="reservation-form"
                        onSubmit={handleReservationSubmit}
                    >
                        <div className="reservation-product-summary">
                            <div>
                                <span>Product</span>
                                <strong>{reservationProduct.name}</strong>
                            </div>

                            <div>
                                <span>Available stock (last loaded)</span>
                                <strong>
                                    {reservationProduct.availableStock}
                                </strong>
                            </div>
                        </div>

                        <div className="form-field">
                            <label htmlFor="reservation-quantity">
                                Reservation Quantity
                            </label>

                            <input
                                id="reservation-quantity"
                                type="number"
                                min="1"
                                step="1"
                                required
                                disabled={hasUnresolvedReservation}
                                value={reservationQuantity}
                                onChange={(event) =>
                                    setReservationQuantity(event.target.value)
                                }
                            />
                        </div>

                        {reservationError && (
                            <div className="alert alert-error">
                                {reservationError}
                            </div>
                        )}

                        <div className="form-actions">
                            <button
                                className="secondary-button"
                                type="button"
                                onClick={closeReservationForm}
                                disabled={
                                    createReservationMutation.isPending ||
                                    hasUnresolvedReservation
                                }
                            >
                                Cancel
                            </button>

                            {isRetryingReservation ? (
                                <button
                                    className="primary-button"
                                    type="button"
                                    onClick={retryReservation}
                                    disabled={createReservationMutation.isPending}
                                >
                                    <RefreshCw size={15} />
                                    Retry Same Request
                                </button>
                            ) : (
                                <button
                                    className="primary-button"
                                    type="submit"
                                    disabled={createReservationMutation.isPending}
                                >
                                    <ShoppingCart size={15} />
                                    {createReservationMutation.isPending
                                        ? "Reserving..."
                                        : "Reserve Inventory"}
                                </button>
                            )}
                        </div>

                        {isRetryingReservation && (
                            <p className="field-hint">
                                The previous request had an uncertain outcome.
                                Retrying reuses the original idempotency key
                                and exact request payload.
                            </p>
                        )}
                    </form>
                </section>
            )}

            {/* RESERVATION RESULT */}

            {reservation && (
                <section className="panel reservation-result">
                    <div className="panel-heading">
                        <div>
                            <p className="eyebrow">RESERVATION RESULT</p>
                            <h3>Reservation Details</h3>
                            <p>
                                Reservation ID: {reservation.reservationId}
                            </p>
                        </div>

                        <span className="status-badge">
                            {reservation.status}
                        </span>
                    </div>

                    <div className="reservation-details-grid">
                        <div>
                            <span>Product ID</span>
                            <strong>#{reservation.productId}</strong>
                        </div>

                        <div>
                            <span>Quantity</span>
                            <strong>{reservation.quantity}</strong>
                        </div>

                        <div>
                            <span>Expires At</span>
                            <strong>{formatDate(reservation.expiresAt)}</strong>
                        </div>

                        <div>
                            <span>Order ID</span>
                            <strong>
                                {reservation.orderId ?? "Not created"}
                            </strong>
                        </div>
                    </div>

                    {reservation.status === "RESERVED" && (
                        <div className="form-actions">
                            <button
                                className="secondary-button"
                                type="button"
                                onClick={() =>
                                    releaseReservationMutation.mutate(
                                        reservation.reservationId
                                    )
                                }
                                disabled={
                                    releaseReservationMutation.isPending ||
                                    confirmReservationMutation.isPending
                                }
                            >
                                <Undo2 size={15} />
                                {releaseReservationMutation.isPending
                                    ? "Releasing..."
                                    : "Release Reservation"}
                            </button>

                            <button
                                className="primary-button"
                                type="button"
                                onClick={() =>
                                    confirmReservationMutation.mutate(
                                        reservation.reservationId
                                    )
                                }
                                disabled={
                                    confirmReservationMutation.isPending ||
                                    releaseReservationMutation.isPending
                                }
                            >
                                <CheckCircle2 size={15} />
                                {confirmReservationMutation.isPending
                                    ? "Confirming..."
                                    : "Confirm and Create Order"}
                            </button>
                        </div>
                    )}

                    {releaseReservationMutation.isSuccess && (
                        <div className="alert alert-success">
                            Reservation released. The backend has processed
                            the inventory release.
                        </div>
                    )}

                    {confirmReservationMutation.isError && (
                        <div className="alert alert-error">
                            {getApiErrorMessage(
                                confirmReservationMutation.error
                            )}
                        </div>
                    )}

                    {releaseReservationMutation.isError && (
                        <div className="alert alert-error">
                            {getApiErrorMessage(
                                releaseReservationMutation.error
                            )}
                        </div>
                    )}
                </section>
            )}

            {/* CONFIRMED ORDER RESULT */}

            {confirmedOrder && (
                <section className="panel">
                    <div className="panel-heading">
                        <div>
                            <p className="eyebrow">ORDER CREATED</p>
                            <h3>Reservation Confirmed</h3>
                            <p>
                                The backend returned a successfully created order.
                            </p>
                        </div>

                        <CheckCircle2 color="#45d6a1" size={24} />
                    </div>

                    <div className="reservation-details-grid">
                        <div>
                            <span>Order ID</span>
                            <strong>#{confirmedOrder.orderId}</strong>
                        </div>

                        <div>
                            <span>Product</span>
                            <strong>{confirmedOrder.productName}</strong>
                        </div>

                        <div>
                            <span>Quantity</span>
                            <strong>{confirmedOrder.quantity}</strong>
                        </div>

                        <div>
                            <span>Total Amount</span>
                            <strong>
                                {formatCurrency(confirmedOrder.totalAmount)}
                            </strong>
                        </div>

                        <div>
                            <span>Status</span>
                            <strong>{confirmedOrder.status}</strong>
                        </div>
                    </div>

                    <p className="muted">
                        You can view this order on the Orders page.
                    </p>
                </section>
            )}
        </div>
    );
}
