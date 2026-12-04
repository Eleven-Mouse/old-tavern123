const DRAFT_KEY = 'reservationDraftCart'

export const getReservationDraft = () => uni.getStorageSync(DRAFT_KEY) || []

export const saveReservationDraft = (items) => {
  uni.setStorageSync(DRAFT_KEY, JSON.parse(JSON.stringify(items)))
}

export const clearReservationDraft = () => uni.removeStorageSync(DRAFT_KEY)
