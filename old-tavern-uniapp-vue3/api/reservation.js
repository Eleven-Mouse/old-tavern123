import api from './api'

export function reservationCreate(data) {
  return api.post('/member/reservation/create', data, { login: true })
}

export function reservationPage(data) {
  return api.get('/member/reservation/page', data, { login: true })
}
