import { useEffect, useState } from 'react';
import { mediaUploadApi } from '../../lib/api';

export default function MediaImage({ mediaId, alt = '' }) {
  const [imageUrl, setImageUrl] = useState('');

  useEffect(() => {
    let cancelled = false;
    let objectUrl = '';
    const controller = new AbortController();
    setImageUrl('');
    mediaUploadApi.get(`/api/v1/media-upload/${encodeURIComponent(mediaId)}/content`, {
      responseType: 'blob',
      signal: controller.signal,
    }).then(({ data }) => {
      if (!cancelled) {
        objectUrl = URL.createObjectURL(data);
        setImageUrl(objectUrl);
      }
    }).catch(() => {
      if (!cancelled) setImageUrl('');
    });
    return () => {
      cancelled = true;
      controller.abort();
      if (objectUrl) URL.revokeObjectURL(objectUrl);
    };
  }, [mediaId]);

  return imageUrl ? <img className="profile-post-image" src={imageUrl} alt={alt} /> : null;
}
