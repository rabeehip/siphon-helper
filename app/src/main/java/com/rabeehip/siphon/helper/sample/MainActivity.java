package com.rabeehip.siphon.helper.sample;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.rabeehip.siphon.helper.SiphonHelper;

import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;


public class MainActivity extends AppCompatActivity implements View.OnClickListener {

    private Button btnStreamingExample;
    private Button btnDownloadingExample;
    private Button btnCommandExample;
    private Button btnUpdate;
    private ProgressBar progressBar;

    private boolean updating = false;
    private final CompositeDisposable compositeDisposable = new CompositeDisposable();

    private static final String TAG = "MainActivity";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initViews();
        initListeners();
    }

    @Override
    protected void onDestroy() {
        compositeDisposable.dispose();
        super.onDestroy();
    }

    private void initListeners() {
        btnStreamingExample.setOnClickListener(this);
        btnDownloadingExample.setOnClickListener(this);
        btnCommandExample.setOnClickListener(this);
        btnUpdate.setOnClickListener(this);
    }

    private void initViews() {
        btnStreamingExample = findViewById(R.id.btn_streaming_example);
        btnDownloadingExample = findViewById(R.id.btn_downloading_example);
        btnCommandExample = findViewById(R.id.btn_command_example);
        btnUpdate = findViewById(R.id.btn_update);
        progressBar = findViewById(R.id.progress_bar);
    }

    @Override
    public void onClick(View v) {
        int id = v.getId();

        if (id == R.id.btn_streaming_example) {
            Intent i = new Intent(MainActivity.this, StreamingExampleActivity.class);
            startActivity(i);

        } else if (id == R.id.btn_downloading_example) {
            Intent i = new Intent(MainActivity.this, DownloadingExampleActivity.class);
            startActivity(i);

        } else if (id == R.id.btn_command_example) {
            Intent i = new Intent(MainActivity.this, CommandExampleActivity.class);
            startActivity(i);

        } else if (id == R.id.btn_update) {
            AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle("Update Channel")
                    .setItems(new String[]{"Stable Releases", "Nightly Releases", "Master Releases"},
                            (dialogInterface, which) -> {
                                if (which == 0)
                                    updateEngine(SiphonHelper.UpdateChannel._STABLE);
                                else if (which == 1)
                                    updateEngine(SiphonHelper.UpdateChannel._NIGHTLY);
                                else
                                    updateEngine(SiphonHelper.UpdateChannel._MASTER);
                            })
                    .create();
            dialog.show();
        }
    }

    private void updateEngine(SiphonHelper.UpdateChannel updateChannel) {
        if (updating) {
            Toast.makeText(MainActivity.this, "Update is already in progress!", Toast.LENGTH_LONG).show();
            return;
        }

        updating = true;
        progressBar.setVisibility(View.VISIBLE);
        Disposable disposable = Observable.fromCallable(() -> SiphonHelper.getInstance().updateEngine(this, updateChannel))
                .subscribeOn(Schedulers.newThread())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(status -> {
                    progressBar.setVisibility(View.GONE);
                    if (status == null) { updating = false; return; }
                    switch (status) {
                        case DONE:
                            Toast.makeText(MainActivity.this, "Update successful " + SiphonHelper.getInstance().versionName(this), Toast.LENGTH_LONG).show();
                            break;
                        case ALREADY_UP_TO_DATE:
                            Toast.makeText(MainActivity.this, "Already up to date " + SiphonHelper.getInstance().versionName(this), Toast.LENGTH_LONG).show();
                            break;
                        default:
                            Toast.makeText(MainActivity.this, status.toString(), Toast.LENGTH_LONG).show();
                            break;
                    }
                    updating = false;
                }, e -> {
                    Log.e(TAG, "failed to update", e);
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this, "update failed", Toast.LENGTH_LONG).show();
                    updating = false;
                });
        compositeDisposable.add(disposable);
    }
}
