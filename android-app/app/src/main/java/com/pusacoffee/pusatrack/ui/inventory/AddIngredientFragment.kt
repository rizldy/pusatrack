package com.pusacoffee.pusatrack.ui.inventory

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.model.Ingredient
import com.pusacoffee.pusatrack.data.model.ProcurementType
import com.pusacoffee.pusatrack.data.repository.InventoryRepository
import com.pusacoffee.pusatrack.data.repository.RepoResult
import com.pusacoffee.pusatrack.databinding.FragmentIngredientFormBinding
import com.pusacoffee.pusatrack.utils.ImageLoader
import com.pusacoffee.pusatrack.utils.IntentHelper
import com.pusacoffee.pusatrack.utils.hideKeyboard
import com.pusacoffee.pusatrack.utils.performLightHaptic
import com.pusacoffee.pusatrack.utils.setOnSafeClickListener
import com.pusacoffee.pusatrack.utils.setupAxisYTransition
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.coroutines.launch

class AddIngredientFragment : Fragment() {

    private var _binding: FragmentIngredientFormBinding? = null
    private val binding get() = _binding!!

    private var selectedProcurement: ProcurementType = ProcurementType.SUPPLIED
    private var selectedPhotoPath: String? = null
    private var pendingCameraFile: File? = null
    private var isSubmitting = false

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        if (success && file != null && file.exists()) {
            selectedPhotoPath = file.absolutePath
            updatePhotoPreview()
        }
    }

    private val pickGalleryLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val savedPath = IntentHelper.copyImageUriToInternalStorage(requireContext(), uri)
            if (savedPath != null) {
                selectedPhotoPath = savedPath
                updatePhotoPreview()
            } else {
                Toast.makeText(requireContext(), "Gagal memuat foto dari galeri.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupAxisYTransition()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentIngredientFormBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.tvScreenTitle.text = "Tambah Bahan"
        binding.btnSubmit.text = "Simpan"
        binding.layoutLockedStock.isVisible = false
        binding.layoutOpeningStock.isVisible = true
        binding.bannerOpeningStockInfo.isVisible = true
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }

        binding.btnTakePhoto.setOnClickListener {
            val (file, uri) = IntentHelper.createCameraPhotoTarget(requireContext())
            pendingCameraFile = file
            takePictureLauncher.launch(uri)
        }
        binding.btnPickGallery.setOnClickListener {
            pickGalleryLauncher.launch("image/*")
        }
        binding.btnRemovePhoto.setOnClickListener {
            selectedPhotoPath = null
            updatePhotoPreview()
        }

        binding.btnProcurementSupplied.setOnClickListener { btn ->
            btn.performLightHaptic()
            selectedProcurement = ProcurementType.SUPPLIED
            updateProcurementUi()
        }
        binding.btnProcurementDirect.setOnClickListener { btn ->
            btn.performLightHaptic()
            selectedProcurement = ProcurementType.DIRECT
            updateProcurementUi()
        }

        val watcher: (Any?) -> Unit = { _ ->
            binding.layoutErrorBanner.isVisible = false
            updateLivePreviews()
        }
        binding.etUsageUnit.doAfterTextChanged(watcher)
        binding.etPackageSize.doAfterTextChanged(watcher)
        binding.etOpeningStock.doAfterTextChanged(watcher)
        binding.etPackagePrice.doAfterTextChanged(watcher)
        binding.etMinPackages.doAfterTextChanged(watcher)

        binding.btnSubmit.setOnSafeClickListener { btn ->
            btn.performLightHaptic()
            hideKeyboard()
            submitForm()
        }

        updatePhotoPreview()
        updateProcurementUi()
        updateLivePreviews()
    }

    private fun updatePhotoPreview() {
        val hasPhoto = ImageLoader.loadPhoto(
            imageView = binding.ivPhotoPreview,
            rawPath = selectedPhotoPath,
            fallbackView = binding.ivPhotoPlaceholder,
            enableCrossfade = true
        )
        binding.btnRemovePhoto.isVisible = hasPhoto
    }

    private fun updateProcurementUi() {
        val ctx = requireContext()
        val suppliedActive = selectedProcurement == ProcurementType.SUPPLIED
        binding.btnProcurementSupplied.setBackgroundResource(
            if (suppliedActive) R.drawable.bg_chip_selected else 0
        )
        binding.btnProcurementSupplied.setTextColor(
            ContextCompat.getColor(ctx, if (suppliedActive) R.color.bg_white else R.color.text_muted)
        )
        binding.btnProcurementDirect.setBackgroundResource(
            if (!suppliedActive) R.drawable.bg_chip_selected else 0
        )
        binding.btnProcurementDirect.setTextColor(
            ContextCompat.getColor(ctx, if (!suppliedActive) R.color.bg_white else R.color.text_muted)
        )
    }

    private fun updateLivePreviews() {
        val unit = binding.etUsageUnit.text?.toString()?.trim().orEmpty().ifEmpty { "satuan" }
        val pkgSize = binding.etPackageSize.text?.toString()?.trim()?.toIntOrNull() ?: 0
        val openingPkg = binding.etOpeningStock.text?.toString()?.trim()?.toIntOrNull() ?: 0
        val pkgPrice = binding.etPackagePrice.text?.toString()?.trim()?.toLongOrNull() ?: 0L
        val minPkg = binding.etMinPackages.text?.toString()?.trim()?.toIntOrNull() ?: 0

        val minUsage = minPkg * pkgSize
        binding.tvMinConversion.text = "= ${Ingredient.formatNumber(minUsage)} $unit"

        val openingUsage = openingPkg * pkgSize
        binding.tvPreviewPrimary.text =
            "Stok awal: ${Ingredient.formatNumber(openingPkg)} × ${Ingredient.formatNumber(pkgSize)} $unit = ${Ingredient.formatNumber(openingUsage)} $unit"

        val unitCost = if (pkgSize > 0) {
            BigDecimal.valueOf(pkgPrice).divide(
                BigDecimal.valueOf(pkgSize.toLong()),
                8,
                RoundingMode.HALF_UP
            )
        } else {
            BigDecimal.ZERO
        }
        binding.tvPreviewUnitCost.text =
            "Harga satuan pakai: ${Ingredient.formatUnitCostValue(unitCost)} per $unit"
    }

    private fun showFormError(message: String) {
        if (_binding == null) return
        binding.tvErrorMessage.text = message
        binding.layoutErrorBanner.isVisible = true
    }

    private fun validateBeforeRequest(
        name: String,
        purchaseUnit: String,
        usageUnit: String,
        pkgSize: Int,
        openingPkg: Int,
        pkgPrice: Long,
        minPkg: Int
    ): String? {
        if (name.trim().isEmpty()) return "Nama bahan baku wajib diisi."
        val isDuplicate = InventoryRepository.getAllIngredients().any {
            it.isActive && it.ingredientName.equals(name.trim(), ignoreCase = true)
        }
        if (isDuplicate) return "Nama bahan baku sudah digunakan."
        if (purchaseUnit.trim().isEmpty() || usageUnit.trim().isEmpty()) {
            return "Satuan pembelian dan satuan penggunaan wajib diisi."
        }
        if (pkgSize <= 0) return "Isi per kemasan harus lebih dari 0."
        if (openingPkg < 0) return "Jumlah stok awal tidak boleh negatif."
        if (pkgPrice < 0L) return "Harga per kemasan tidak boleh negatif."
        if (minPkg < 0) return "Batas minimum tidak boleh negatif."
        return null
    }

    private fun submitForm() {
        if (isSubmitting) return

        val name = binding.etName.text?.toString().orEmpty()
        val purchaseUnit = binding.etPurchaseUnit.text?.toString().orEmpty()
        val usageUnit = binding.etUsageUnit.text?.toString().orEmpty()
        val pkgSize = binding.etPackageSize.text?.toString()?.trim()?.toIntOrNull() ?: 0
        val openingPkg = binding.etOpeningStock.text?.toString()?.trim()?.toIntOrNull() ?: 0
        val pkgPrice = binding.etPackagePrice.text?.toString()?.trim()?.toLongOrNull() ?: -1L
        val minPkg = binding.etMinPackages.text?.toString()?.trim()?.toIntOrNull() ?: -1

        val validationError = validateBeforeRequest(
            name = name,
            purchaseUnit = purchaseUnit,
            usageUnit = usageUnit,
            pkgSize = pkgSize,
            openingPkg = openingPkg,
            pkgPrice = pkgPrice,
            minPkg = minPkg
        )
        if (validationError != null) {
            showFormError(validationError)
            return
        }

        val appContext = requireContext().applicationContext
        isSubmitting = true
        binding.btnSubmit.isEnabled = false
        binding.btnSubmit.text = "Menyimpan..."

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val result = InventoryRepository.createIngredientToApi(
                    name = name,
                    purchaseUnit = purchaseUnit,
                    usageUnit = usageUnit,
                    packageSize = pkgSize,
                    openingStockPackages = openingPkg,
                    packagePrice = pkgPrice,
                    minimumStockPackages = minPkg,
                    procurementType = selectedProcurement,
                    imagePath = selectedPhotoPath,
                    context = appContext
                )
                if (_binding == null) return@launch

                when (result) {
                    is RepoResult.Success -> {
                        Toast.makeText(
                            requireContext(),
                            "Bahan baku berhasil ditambahkan.",
                            Toast.LENGTH_SHORT
                        ).show()
                        findNavController().navigateUp()
                    }
                    is RepoResult.Error -> showFormError(result.message)
                }
            } finally {
                isSubmitting = false
                _binding?.btnSubmit?.isEnabled = true
                _binding?.btnSubmit?.text = "Simpan"
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}