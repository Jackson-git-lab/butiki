import type { CommerceComponents as components } from "@butiki/api-client"
import { api } from "../api"
import { call } from "../auth/auth-api"
import { withRefresh } from "../onboarding/shop-api"

export type Product = components["schemas"]["ProductResponse"]
export type ProductRequest = components["schemas"]["ProductRequest"]
export type ProductImage = components["schemas"]["ProductImage"]
export type ProductPage = components["schemas"]["ProductPage"]
export type Category = components["schemas"]["CategoryResponse"]
export type ProductStatus = NonNullable<Product["status"]>

export const PAGE_SIZE = 20

export interface ProductQuery {
  q?: string
  status?: ProductStatus
  categoryId?: string
  page?: number
}

export function listProducts(shopId: string, query: ProductQuery = {}) {
  return call(() =>
    withRefresh(() =>
      api.commerce.GET("/shops/{shopId}/products", {
        params: {
          path: { shopId },
          query: {
            q: query.q || undefined,
            status: query.status,
            categoryId: query.categoryId,
            page: query.page ?? 0,
            size: PAGE_SIZE,
          },
        },
      }),
    ),
  )
}

export function getProduct(shopId: string, productId: string) {
  return call(() =>
    withRefresh(() =>
      api.commerce.GET("/shops/{shopId}/products/{productId}", { params: { path: { shopId, productId } } }),
    ),
  )
}

export function createProduct(shopId: string, body: ProductRequest) {
  return call(() =>
    withRefresh(() => api.commerce.POST("/shops/{shopId}/products", { params: { path: { shopId } }, body })),
  )
}

export function updateProduct(shopId: string, productId: string, body: ProductRequest) {
  return call(() =>
    withRefresh(() =>
      api.commerce.PUT("/shops/{shopId}/products/{productId}", { params: { path: { shopId, productId } }, body }),
    ),
  )
}

export function archiveProduct(shopId: string, productId: string) {
  return call(() =>
    withRefresh(() =>
      api.commerce.DELETE("/shops/{shopId}/products/{productId}", { params: { path: { shopId, productId } } }),
    ),
  )
}

export function listCategories(shopId: string) {
  return call(() => withRefresh(() => api.commerce.GET("/shops/{shopId}/categories", { params: { path: { shopId } } })))
}

export function createCategory(shopId: string, name: string) {
  return call(() =>
    withRefresh(() =>
      api.commerce.POST("/shops/{shopId}/categories", { params: { path: { shopId } }, body: { name } }),
    ),
  )
}
