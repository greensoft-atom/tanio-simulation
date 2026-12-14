using UnityEngine;
using UnityEngine.SceneManagement;

public class AllReferencesManager : MonoBehaviour
{
	[Header("COMMON REFERENCES")]
	public Rigidbody thisRb;

	public Transform thisTr;

	public ShootManager shootManager;

	public MobGeneratingManager mobGeneratingManager;

	public MobGeneratingManager_Multiplayer mobGeneratingManager_Multiplayer;

	public StatsManager statsManager;

	public UpgradeManager upgradeManager;

	public VisibilityManager visibilityManager;

	[Header("PLAYER REFERENCES")]
	public PlayerMovement playerMovement;

	[Header("ENEMY REFERENCES")]
	public AIMovement aiMovement;

	[Header("MULTIPLAYER ENEMY REFERENCES")]
	public MultiplayerEnemyMovement multiplayerEnemyMovement;

	[Header("ROTATION")]
	public Transform upgradesTr;

	public Transform meshTr;

	public Transform mobGenRotateTr;

	public static bool isMulti;

	public MPUi_Manager mpUi_Manager;

	public RotateType rotateType { get; set; }

	public Transform currentBodieTr { get; set; }

	public Transform rotateTr
	{
		get
		{
			if (upgradeManager.currentBaseUpgrade.cannonType == CannonType.MOB_GENERATING_CANNONS)
			{
				return mobGenRotateTr;
			}
			if (rotateType == RotateType.MESH)
			{
				return meshTr;
			}
			if (rotateType == RotateType.CANNON)
			{
				return upgradesTr;
			}
			if (rotateType == RotateType.ROLLING)
			{
				return upgradesTr;
			}
			return meshTr;
		}
	}

	public Transform rollingTr
	{
		get
		{
			if (rotateType == RotateType.ROLLING)
			{
				return currentBodieTr;
			}
			return null;
		}
	}

	public bool isPlayer { get; set; }

	public bool isAI { get; set; }

	public bool isOnlinePlayer { get; set; }

	public Ui_Manager ui_Manager { get; set; }

	public AIEnemies_Manager aiEnemies_Manager { get; set; }

	public MultiplayerController multiplayerController { get; set; }

	public GameValues_Manager gameValues_Manager { get; set; }

	public GameUi_Manager gameUi_Manager { get; set; }

	public GameController gameController { get; set; }

	public Shapes_Manager shapes_Manager { get; set; }

	public Diamonds_Manager diamonds_Manager { get; set; }

	public Particles_Manager particles_Manager { get; set; }

	public Audio_Manager audio_Manager { get; set; }

	public SmoothCameraFollow smoothCameraFollow { get; set; }

	public Protection_Manager protection_Manager { get; set; }

	public BulletPoolManager bulletPoolManager { get; set; }

	private void Awake()
	{
		isMulti = SceneManager.GetActiveScene().name.Equals("MultiplayerScene");
		isPlayer = playerMovement != null;
		isAI = aiMovement != null;
		isOnlinePlayer = multiplayerEnemyMovement != null;
		if (!isMulti)
		{
			ui_Manager = GameObject.FindWithTag("Ui_Manager").GetComponent<Ui_Manager>();
			aiEnemies_Manager = GameObject.FindWithTag("AIEnemies_Manager").GetComponent<AIEnemies_Manager>();
		}
		else
		{
			mpUi_Manager = GameObject.Find("MPUi_Manager").GetComponent<MPUi_Manager>();
			multiplayerController = GameObject.FindGameObjectWithTag("MultiplayerController").GetComponent<MultiplayerController>();
		}
		gameValues_Manager = GameObject.FindWithTag("GameValues_Manager").GetComponent<GameValues_Manager>();
		gameUi_Manager = GameObject.FindWithTag("GameUi_Manager").GetComponent<GameUi_Manager>();
		gameController = GameObject.FindWithTag("GameController").GetComponent<GameController>();
		shapes_Manager = GameObject.FindWithTag("Shapes_Manager").GetComponent<Shapes_Manager>();
		diamonds_Manager = GameObject.FindWithTag("Diamonds_Manager").GetComponent<Diamonds_Manager>();
		particles_Manager = GameObject.FindWithTag("Particles_Manager").GetComponent<Particles_Manager>();
		audio_Manager = GameObject.FindWithTag("Audio_Manager").GetComponent<Audio_Manager>();
		smoothCameraFollow = GameObject.FindWithTag("MainCamera").GetComponent<SmoothCameraFollow>();
		bulletPoolManager = GameObject.FindGameObjectWithTag("BulletPoolManager").GetComponent<BulletPoolManager>();
		protection_Manager = GetComponent<Protection_Manager>();
	}

	public void InitiazeTransforms()
	{
		meshTr.rotation = Quaternion.identity;
		upgradesTr.rotation = Quaternion.identity;
		mobGenRotateTr.rotation = Quaternion.identity;
	}

	public void SetRotationType(RotateType tempType, Transform tempTransform)
	{
		rotateType = tempType;
		currentBodieTr = tempTransform;
	}
}
