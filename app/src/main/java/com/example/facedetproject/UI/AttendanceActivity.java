package com.example.facedetproject.UI;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.util.Base64;
import android.util.Log;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.ankai.coredvr.DvrMonitor;
import com.ankai.coredvr.IDvr;
import com.ankai.coredvr.MyDvr;
import com.ankai.coredvr.callback.OnCaptureMjpegCompletionCallback;
import com.ankai.coredvr.callback.OnConnectedCallback;
import com.ankai.coredvr.callback.OnDisconnectedCallback;
import com.ankai.coredvr.callback.OnInitializedCallback;
import com.example.facedetproject.Connection.API;
import com.example.facedetproject.Models.AttendanceModels.AcknowledgeClass;
import com.example.facedetproject.Models.AttendanceModels.AttendanceRequestModel;
import com.example.facedetproject.Models.AttendanceModels.AttendanceResponseModel;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.example.facedetproject.Adapter.ReportViewAdapter;
import com.example.facedetproject.MainActivity;
import com.example.facedetproject.R;
import com.example.facedetproject.Utils.AppPrefManager;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Timer;
import java.util.TimerTask;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AttendanceActivity extends AppCompatActivity {
    private static final String TAG = "Attendance Activity";
    FrameLayout flStream;
    RecyclerView rvReports;
    ImageView btnBackAttendance;
    private AppPrefManager appPrefManager;

    String filename = "";
    ReportViewAdapter adapter;
    Boolean isResponseFromServer = true;
    Timer timer;
    /*For dvr*/
    private IDvr mDvr;
    private DvrMonitor mDvrMonitor;
    private SurfaceView mSurfaceView;
    long startTime;


    private DvrMonitor.Listener mDvrMonitorListener = new DvrMonitor.Listener() {
        @Override
        public void atMounted(String dvrFilename) {
            if (mDvr != null && !mDvr.isConnected()) {
                mDvr.connect(dvrFilename);
            }
        }

        @Override
        public void onMounted(String dvrFilename) {
            if (mDvr != null && !mDvr.isConnected()) {
                mDvr.connect(dvrFilename);
            }
        }

        @Override
        public void onUnmounted(String dvrFilename) {
        }
    };

    @Override
    public void onBackPressed() {

    }

    @Override
    protected void onDestroy() {
        destroyDvr();
        Log.i(TAG, "onDestroy: ");
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        Log.i(TAG, "onPause: ");
        destroyDvr();
        super.onPause();
    }

    @Override
    protected void onResume() {
        createDvr();
        super.onResume();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_attendance);
        flStream = findViewById(R.id.flStream);
        rvReports = findViewById(R.id.rvReports);
        btnBackAttendance = findViewById(R.id.btnBackAttendance);
        appPrefManager = new AppPrefManager(this);
        createDvr();

        btnBackAttendance.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showDeviceIdDialog();
            }
        });
    }



    private void destroyDvr() {
        Log.i(TAG, "destroyDvr");
        if (mDvrMonitor != null) {
            mDvrMonitor.unregister();
            mDvrMonitor = null;
        }
        if (mDvr != null) {
            mDvr.destroy();
            mDvr = null;
        }
    }

    private void createDvr() {
        Log.i(TAG, "createDvr");
        if (mDvr == null) {
            mDvr = MyDvr.create();
            mDvr.setOnConnectedCallback(new OnConnectedCallback() {
                @Override
                public void onConnect(IDvr dvr) {
                    Log.i(TAG, "onConnect");
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            addSurfaceView();
                        }
                    });
                }
            });
            mDvr.setOnDisconnectedCallback(new OnDisconnectedCallback() {
                @Override
                public void onDisconnected(IDvr dvr) {
                    Log.i(TAG, "onDisconnected");
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            removeSurfaceView();
                        }
                    });
                }
            });
            mDvr.setOnInitializedCallback(new OnInitializedCallback() {
                @Override
                public void onInitialized(IDvr dvr) {
                    Log.i(TAG, "onInitialized");
                }
            });

            /*Callback for image*/
            mDvr.setOnCaptureMjpegCompletionCallback(new OnCaptureMjpegCompletionCallback() {
                @Override
                public void onCompletion(IDvr iDvr, String s) {
                    System.out.println("inside video callback method");
                    File dir = Environment.getExternalStorageDirectory();
                    File target = new File(dir, "captures");
                    if (!target.exists())
                        target.mkdirs();
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                sendFiletoServer(target);
                            }
                            catch (Exception e){
                                e.printStackTrace();
                            }
                        }
                    });

                }
            });
        }
        if (mDvrMonitor == null) {
            mDvrMonitor = new DvrMonitor(this, mDvrMonitorListener);
            mDvrMonitor.register();
        }
    }

    private void sendFiletoServer(File target) {
        File[] files = target.listFiles();
        if (files.length > 0) {
            File uploadFile = new File(target, files[0].getName());
            System.out.println("upload file is " + uploadFile);
            Uri uri = Uri.fromFile(uploadFile);
            uploadFile = new File(uri.getPath());
            System.out.println("new upload file is " + uploadFile);

            /*Direct image transfer*/
//            RequestBody requestBody = RequestBody.create(MediaType.parse("multipart/form-data"), uploadFile);
//            MultipartBody.Part parts = MultipartBody.Part.createFormData("image_base64", uploadFile.getName(), requestBody);
//            RequestBody idBody = RequestBody.create(MediaType.parse("text/plain"),
//                    appPrefManager.getDeviceId());
//            Call<AttendanceResponseModel> call = API.getClient(appPrefManager.getUrl()).validateUserMultipart(parts,idBody);
//            File finalUploadFile = uploadFile;
//            File finalUploadFile1 = finalUploadFile;
//            call.enqueue(new Callback<AttendanceResponseModel>() {
//                @Override
//                public void onResponse(Call<AttendanceResponseModel> call, Response<AttendanceResponseModel> response) {
//                    long stopTime = System.nanoTime();
//                    System.out.println("eta chha duration " + (stopTime - startTime) / 1000000000 + "Seconds");
//                    System.out.println("response code is " + response.code());
//                    isResponseFromServer = true;
//                    finalUploadFile1.delete();
//                    if (response.body() != null) {
//                        AttendanceResponseModel responseModel = response.body();
//                        ArrayList<AcknowledgeClass> acknowledgeClasses = responseModel.getAcknowledge();
//                        if (!acknowledgeClasses.isEmpty()) {
//                            rvReports.setLayoutManager(new GridLayoutManager(AttendanceActivity.this, 1));
//                            rvReports.setAdapter(null);
//                            System.out.println("recycler view removed");
//                            System.out.println("length of acknowledgeClasses" + acknowledgeClasses.size());
//                            adapter = new ReportViewAdapter(AttendanceActivity.this, acknowledgeClasses);
//                            rvReports.setAdapter(adapter);
//                        }
//                    } else {
//                        System.out.println("error exception from the server");
//                    }
//                }
//
//                @Override
//                public void onFailure(Call<AttendanceResponseModel> call, Throwable t) {
//                    finalUploadFile1.delete();
//                    isResponseFromServer = true;
//                    System.out.println("failure ko message is " + t.getMessage());
//                    System.out.println("failure ko localised message is " + t.getLocalizedMessage());
//                    System.out.println("failure ko cause is " + t.getCause());
//                }
//            });


//            /*From base64*/
//            Bitmap myBitmap = BitmapFactory.decodeFile(uploadFile.getAbsolutePath());
//            ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
//            myBitmap.compress(Bitmap.CompressFormat.JPEG, 100, byteArrayOutputStream);
//            byte[] byteArray = byteArrayOutputStream.toByteArray();
//            String encodedimagedata = Base64.encodeToString(byteArray, Base64.DEFAULT);
//            AttendanceRequestModel requestModel = new AttendanceRequestModel();
//            requestModel.setDevice(appPrefManager.getDeviceId());
//            requestModel.setImage_base64(encodedimagedata);
//            Call<AttendanceResponseModel> call = API.getClient(appPrefManager.getUrl()).validateUser(requestModel);
//            isResponseFromServer = false;
//             finalUploadFile = uploadFile;
//            System.out.println("call request is " + call.request());
//            call.enqueue(new Callback<AttendanceResponseModel>() {
//                @Override
//                public void onResponse(Call<AttendanceResponseModel> call, Response<AttendanceResponseModel> response) {
//                    long stopTime = System.nanoTime();
//                    System.out.println("eta chha duration "+ (stopTime - startTime) / 1000000000 + "Seconds");
//                    System.out.println("response code is " + response.code());
//                    isResponseFromServer = true;
//                    finalUploadFile.delete();
//                    if (response.body()!=null){
//                        AttendanceResponseModel responseModel = response.body();
//                        ArrayList<AcknowledgeClass> acknowledgeClasses = responseModel.getAcknowledge();
//                        if (!acknowledgeClasses.isEmpty()){
//                            rvReports.setLayoutManager(new GridLayoutManager(AttendanceActivity.this, 1));
//                            rvReports.setAdapter(null);
//                            System.out.println("recycler view removed");
//                            System.out.println("length of acknowledgeClasses" + acknowledgeClasses.size());
//                            adapter = new ReportViewAdapter(AttendanceActivity.this,acknowledgeClasses);
//                            rvReports.setAdapter(adapter);
//                        }
//                     }
//                    else {
//                        System.out.println("error exception from the server");
//                    }
//                }
//
//                @Override
//                public void onFailure(Call<AttendanceResponseModel> call, Throwable t) {
//                    finalUploadFile.delete();
//                    isResponseFromServer = true;
//                    System.out.println("failure ko message is " + t.getMessage());
//                    System.out.println("failure ko localised message is " + t.getLocalizedMessage());
//                    System.out.println("failure ko cause is " + t.getCause());
//                }
//            });

            /*save image from file to imageview*/
            Bitmap bmp = BitmapFactory.decodeFile(uri.getPath());

//            ImageView img  = (ImageView) findViewById(R.id.ivDemo);
//            img.setImageBitmap(bmp);
        }
    }


    private void addSurfaceView() {
        Log.i(TAG, "addSurfaceView");
        if (mSurfaceView == null) {
            mSurfaceView = new SurfaceView(this);
            mSurfaceView.getHolder().addCallback(new SurfaceHolder.Callback() {
                @Override
                public void surfaceCreated(SurfaceHolder holder) {
                    if (mDvr != null)
                        mDvr.addSurface(holder);
                    gotoTimerFunction();
                }

                @Override
                public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
                }

                @Override
                public void surfaceDestroyed(SurfaceHolder holder) {
                    if (mDvr != null)
                        mDvr.removeSurface(holder);
                }
            });
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER);
            mSurfaceView.setLayoutParams(params);
            flStream.addView(mSurfaceView);
        }
    }

    private void gotoTimerFunction() {
        int delay = 0; // delay for 0 sec.
//        int period = 1000 * 60 * 10; // repeat every 10 min.
        int period = 1000 * 5; // repeat every 5 sec.
        timer = new Timer();
        timer.scheduleAtFixedRate(new TimerTask() {
            public void run() {
                if (isResponseFromServer) {
                    captureImage();
                }
            }
        }, delay, period);
    }

    private void captureImage() {
        System.out.println("capture image successfully");
        File dir = Environment.getExternalStorageDirectory();
        File target = new File(dir, "captures");
        if (!target.exists())
            target.mkdirs();
        filename = target.getAbsolutePath() + "/" + System.currentTimeMillis() + ".jpg";
        System.out.println("filename is " + filename);
        startTime = System.nanoTime();
        mDvr.captureMjpeg(filename);
    }

    private void removeSurfaceView() {
        Log.i(TAG, "removeSurfaceView");
        if (mSurfaceView != null) {
            flStream.removeView(mSurfaceView);
            mSurfaceView = null;
        }
    }

    private void showDeviceIdDialog() {
        Dialog dialog = new Dialog(AttendanceActivity.this);
        dialog.setContentView(R.layout.device_id_dialog_layout);
        dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dialog.setCancelable(false);
        TextView btnCancel = dialog.findViewById(R.id.btnCancel);
        TextView btnConfirm = dialog.findViewById(R.id.btnConfirm);
        TextView tvTitleDialog = dialog.findViewById(R.id.tvTitleDialog);
        TextInputEditText etDeviceId = dialog.findViewById(R.id.etDeviceId);
        TextInputLayout etIdLayout = dialog.findViewById(R.id.etIdLayout);
        TextInputEditText etPassword = dialog.findViewById(R.id.etPassword);
        TextInputLayout etUrlLayout = dialog.findViewById(R.id.etUrlLayout);
        etDeviceId.setVisibility(View.GONE);
        etIdLayout.setVisibility(View.GONE);
        etUrlLayout.setVisibility(View.GONE);

        tvTitleDialog.setText("Enter password to proceed");
        btnCancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        btnConfirm.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String enteredPassword = (!etPassword.getText().toString().isEmpty()) ? etPassword.getText().toString() : "";
                System.out.println("entered password ko value: " + enteredPassword);
                if (enteredPassword.equals("")) {
                    tvTitleDialog.setText("Enter Password first");
                    tvTitleDialog.setTextColor(Color.parseColor("#FF0000"));
                } else {
                    if (enteredPassword.equals(appPrefManager.getPassword())) {
                        if (timer != null) timer.cancel();
                        startActivity(new Intent(AttendanceActivity.this, MainActivity.class));
                        dialog.dismiss();
                    } else {
                        tvTitleDialog.setText("Incorrect password!!!");
                        tvTitleDialog.setTextColor(Color.parseColor("#FF0000"));
                    }
                }
            }
        });
        dialog.show();
    }

}
