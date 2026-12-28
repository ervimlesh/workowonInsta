import { useEffect, useState } from 'react';
import { ArrowLeft, ImagePlus, Send, X } from 'lucide-react';
import { Link, useNavigate } from 'react-router-dom';
import { contentPostApi, mediaUploadApi } from '../../lib/api';
import { profileName } from '../../lib/profile';
import { useSession } from '../../state/session';

const CONTENT_BASE = '/api/v1';
const errorMessage = (error, fallback) => (
  error.response?.data?.detail
    ?? error.response?.data?.message
    ?? fallback
);

export default function CreatePostPage() {
  const user = useSession((state) => state.user);
  const navigate = useNavigate();
  const [caption, setCaption] = useState('');
  const [image, setImage] = useState(null);
  const [previewUrl, setPreviewUrl] = useState('');
  const [uploadedMedia, setUploadedMedia] = useState(null);
  const [draftId, setDraftId] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => () => {
    if (previewUrl) URL.revokeObjectURL(previewUrl);
  }, [previewUrl]);

  const selectImage = (event) => {
    const file = event.target.files?.[0] ?? null;
    if (previewUrl) URL.revokeObjectURL(previewUrl);
    setPreviewUrl(file ? URL.createObjectURL(file) : '');
    setImage(file);
    setUploadedMedia(null);
    setError('');
  };

  const removeImage = () => {
    if (previewUrl) URL.revokeObjectURL(previewUrl);
    setPreviewUrl('');
    setImage(null);
    setUploadedMedia(null);
  };

  const publish = async (event) => {
    event.preventDefault();
    const text = caption.trim();
    if (!text) return;
    setSubmitting(true);
    setError('');

    let media = uploadedMedia;
    try {
      if (image && !media) {
        const formData = new FormData();
        formData.append('file', image);
        const { data } = await mediaUploadApi.post('/api/v1/media-upload/uploads', formData);
        media = data;
        setUploadedMedia(data);
      }
    } catch (requestError) {
      setError(errorMessage(requestError, 'The image could not be uploaded.'));
      setSubmitting(false);
      return;
    }

    let postId = draftId;
    try {
      if (!postId) {
        const postMedia = media
          ? [{ mediaId: media.mediaId, sortOrder: 0, altText: '' }]
          : [];
        const { data } = await contentPostApi.post(`${CONTENT_BASE}/posts`, {
          caption: text,
          media: postMedia,
        });
        postId = data.id;
        setDraftId(postId);
      }
    } catch (requestError) {
      setError(errorMessage(requestError, 'Your draft could not be saved.'));
      setSubmitting(false);
      return;
    }

    try {
      await contentPostApi.post(`${CONTENT_BASE}/posts/${encodeURIComponent(postId)}/publish`);
      navigate('/profile/me');
    } catch (requestError) {
      setError(`Draft saved. ${errorMessage(requestError, 'Publishing failed; retry when services are available.')}`);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <section className="create-post-page">
      <header className="create-post-heading">
        <Link to="/profile/me" aria-label="Back to profile"><ArrowLeft size={19} /></Link>
        <div><p className="social-eyebrow">Share with your circle</p><h1>Create a post</h1></div>
      </header>
      <form className="create-post-form" onSubmit={publish}>
        <div className="create-post-author">
          <span>{profileName(user, true).slice(0, 1).toUpperCase()}</span>
          <strong>{profileName(user, true)}</strong>
        </div>
        <label className="visually-hidden" htmlFor="post-caption">Post caption</label>
        <textarea
          id="post-caption"
          value={caption}
          onChange={(event) => setCaption(event.target.value)}
          placeholder="What would you like to share?"
          maxLength={5000}
          rows={8}
          required
          disabled={Boolean(draftId)}
        />
        {previewUrl && (
          <div className="create-post-image-preview">
            <img src={previewUrl} alt="Selected post upload preview" />
            {!draftId && (
              <button type="button" aria-label="Remove selected image" onClick={removeImage}>
                <X size={16} />
              </button>
            )}
          </div>
        )}
        {!draftId && (
          <label className="create-post-image-picker">
            <ImagePlus size={17} />
            <span>{image ? image.name : 'Add an image (JPEG, PNG, GIF; max 10 MB)'}</span>
            <input
              type="file"
              accept="image/jpeg,image/png,image/gif"
              onChange={selectImage}
              aria-label="Choose an image"
            />
          </label>
        )}
        <div className="create-post-footer">
          <span>{caption.length}/5000</span>
          <button type="submit" disabled={submitting || !caption.trim()}>
            <Send size={16} />{submitting ? 'Publishing…' : draftId ? 'Retry publish' : 'Publish'}
          </button>
        </div>
        {error && <p className="social-message error" role="alert">{error}</p>}
      </form>
    </section>
  );
}
