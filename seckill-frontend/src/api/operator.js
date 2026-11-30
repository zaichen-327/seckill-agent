import request from './request'

export function getOperatorActivities() {
  return request.get('/operator/activities')
}

export function createOperatorActivity(data) {
  return request.post('/operator/activities', data)
}

export function submitOperatorActivity(id) {
  return request.post('/operator/activities/' + id + '/submit')
}
