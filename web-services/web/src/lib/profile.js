const generatedHandle = /^user-[a-f\d]{12}$/i;

export function profileName(profile, isOwner = false) {
  if (profile?.displayName?.trim()) return profile.displayName.trim();
  if (profile?.handle && !generatedHandle.test(profile.handle)) return profile.handle;
  return isOwner ? 'Add your name' : 'Member';
}

export function visibleHandle(handle) {
  return handle && !generatedHandle.test(handle) ? handle : '';
}
