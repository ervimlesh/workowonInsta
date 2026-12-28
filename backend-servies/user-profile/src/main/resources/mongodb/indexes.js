db.users.createIndex({handle:1},{unique:true});
db.users.createIndex({emailNormalized:1},{unique:true});
db.users.createIndex({phoneE164:1},{unique:true,sparse:true});
db.oauth_accounts.createIndex({provider:1,providerSubject:1},{unique:true});
db.oauth_accounts.createIndex({userId:1});
db.user_settings.createIndex({userId:1},{unique:true});
