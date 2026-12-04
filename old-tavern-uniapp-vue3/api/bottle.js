import api from './api'

export const myBottles = data => api.get('/member/bottle-storage/my-page', data, { login: true })
export const bottlePhotoIds = storageId => api.get('/member/bottle-photos/ids', { storageId }, { login: true })
