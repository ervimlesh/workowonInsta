import axios from 'axios';

const createApiClient = (baseURL) => {
  const client = axios.create({ baseURL, timeout: 10000 });
  client.interceptors.request.use((config) => {
    const token = sessionStorage.getItem('access_token');
    if (token) config.headers.Authorization = `Bearer ${token}`;
    return config;
  });
  return client;
};

export const api = createApiClient(
  import.meta.env.VITE_API_USER_PROFILE_URL ?? window.location.origin,
);

export const socialGraphApi = createApiClient(
  import.meta.env.VITE_API_SOCIAL_GRAPH_URL ?? window.location.origin,
);

export const contentPostApi = createApiClient(
  import.meta.env.VITE_API_CONTENT_POST_URL ?? window.location.origin,
);

export const mediaUploadApi = createApiClient(
  import.meta.env.VITE_API_MEDIA_UPLOAD_URL ?? window.location.origin,
);

export async function getUserProfiles(ids) {
  const uniqueIds = [...new Set(ids)].filter(Boolean);
  const profiles = [];
  for (let index = 0; index < uniqueIds.length; index += 100) {
    const params = new URLSearchParams();
    uniqueIds.slice(index, index + 100).forEach((id) => params.append('ids', id));
    const { data } = await api.get(`/api/v1/identity-profile/user/profiles?${params}`);
    profiles.push(...data);
  }
  return profiles;
}
