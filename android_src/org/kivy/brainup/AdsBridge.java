package org.brainup.brainup;

import android.app.Activity;
import android.content.Intent;
import android.util.Log;

import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.rewarded.RewardedAd;
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback;

public class AdsBridge {
    private static final String TAG = "AdsBridge";
    private final Activity mActivity;
    private RewardedAd rewardedAd;
    private boolean isLoadingAd = false;
    private boolean rewardEarned = false;   // ← новый флаг

    // ВРЕМЕННО для тестов — Google test rewarded unit:
    // private static final String REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917";
    // Перед релизом вернуть свой production:
    private static final String REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917";
    public static final String ACTION_REWARDED = "org.brainup.ACTION_REWARDED";

    public AdsBridge(Activity activity) {
        this.mActivity = activity;
        mActivity.runOnUiThread(() -> {
            MobileAds.initialize(activity, initializationStatus -> {
                Log.d(TAG, "MobileAds initialized");
            });
        });
    }

    public void showRewarded() {
        mActivity.runOnUiThread(() -> {
            if (isLoadingAd) {
                Log.d(TAG, "Already loading ad...");
                return;
            }
            isLoadingAd = true;
            rewardEarned = false;   // ← сбрасываем перед каждой загрузкой
            AdRequest adRequest = new AdRequest.Builder().build();

            RewardedAd.load(mActivity, REWARDED_AD_UNIT_ID, adRequest, new RewardedAdLoadCallback() {
                @Override
                public void onAdLoaded(RewardedAd ad) {
                    Log.d(TAG, "Rewarded ad loaded");
                    isLoadingAd = false;
                    rewardedAd = ad;
                    showAdNow();
                }

                @Override
                public void onAdFailedToLoad(LoadAdError adError) {
                    Log.e(TAG, "Failed to load rewarded ad: " + adError.getMessage());
                    isLoadingAd = false;
                    sendRewardBroadcast(0);
                }
            });
        });
    }

    private void showAdNow() {
        if (rewardedAd == null) {
            Log.e(TAG, "Rewarded ad is not ready");
            sendRewardBroadcast(0);
            return;
        }

        rewardedAd.setFullScreenContentCallback(new FullScreenContentCallback() {
            @Override
            public void onAdShowedFullScreenContent() {
                Log.d(TAG, "Ad showed fullscreen content");
            }

            @Override
            public void onAdDismissedFullScreenContent() {
                Log.d(TAG, "Ad dismissed");
                rewardedAd = null;
                // ← ключевое: если награда НЕ была получена (крестик/выход),
                //    уведомляем Python amount = 0 → он сбросит _is_showing и ничего не начислит
                if (!rewardEarned) {
                    sendRewardBroadcast(0);
                }
                rewardEarned = false;
            }

            @Override
            public void onAdFailedToShowFullScreenContent(AdError adError) {
                Log.e(TAG, "Ad failed to show: " + adError.getMessage());
                rewardedAd = null;
                sendRewardBroadcast(0);
            }
        });

        rewardedAd.show(mActivity, rewardItem -> {
            rewardEarned = true;   // ← помечаем ДО broadcast, чтобы onAdDismissed не отправил 0
            int amount = rewardItem.getAmount();
            Log.d(TAG, "User earned reward: " + amount);
            sendRewardBroadcast(amount);
        });
    }

    private void sendRewardBroadcast(int amount) {
        try {
            Intent i = new Intent(ACTION_REWARDED);
            i.setPackage(mActivity.getPackageName());
            i.putExtra("amount", amount);
            mActivity.sendBroadcast(i);
        } catch (Exception e) {
            Log.e(TAG, "Failed to send reward broadcast", e);
        }
    }
}