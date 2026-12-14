using System;
using System.Collections;
using DG.Tweening;
using UnityEngine;

public class PlayerMovement : MonoBehaviour
{
	[Header("References")]
	public AllReferencesManager referencesManager;

	[Header("Audio")]
	public AudioSource audioSource_fire;

	public AudioClip shoot1;

	public AudioClip shoot2;

	[Header("Debug")]
	public bool autoFire;

	private bool moving;

	private bool shooting;

	private bool wasShooting;

	private bool shootSoundFlag;

	private Quaternion rot = Quaternion.identity;

	private Vector3 moveDir = Vector3.zero;

	private Vector3 joystickDir = Vector3.zero;

	private Vector3 positionVector;

	private Vector3 velocityVector;

	private WaitForSeconds delay = new WaitForSeconds(10f);

	private MeshRenderer thisMesh;

	private DOTweenAnimation tweenDamage;

	private Color32 StartColor;

	public string displayName { get; set; }

	private void Start()
	{
		referencesManager.gameUi_Manager.game_Gui.expSlider.maxValue = (int)referencesManager.gameController.ExpPerLevel(referencesManager.upgradeManager.level);
	}

	private void Update()
	{
		if (AllReferencesManager.isMulti)
		{
			referencesManager.multiplayerController.SendPlayerUpdatePosition();
			referencesManager.multiplayerController.SendPlayerUpdateInfo();
		}
		moving = referencesManager.gameUi_Manager.game_Gui.joystick.joystickMovement.isDraging;
		shooting = referencesManager.gameUi_Manager.game_Gui.joystick.joystickShoot.isDraging;
		if (Input.GetKeyDown(KeyCode.F))
		{
			autoFire = !autoFire;
		}
		if (autoFire)
		{
			shooting = true;
		}
		if (moving)
		{
			joystickDir = referencesManager.gameUi_Manager.game_Gui.joystick.joystickMovement.GetInputDirection();
			moveDir.Set(joystickDir.x, 0f, joystickDir.y);
			if (referencesManager.statsManager.neverDie)
			{
				StopNeverDie();
			}
		}
		if (shooting)
		{
			wasShooting = true;
			rot = Quaternion.Euler(new Vector3(0f, referencesManager.gameUi_Manager.game_Gui.joystick.joystickShoot.GetInputAngles(), 0f));
			referencesManager.rotateTr.rotation = rot;
			Shoot();
			if (referencesManager.statsManager.neverDie)
			{
				StopNeverDie();
			}
		}
		else if (wasShooting)
		{
			wasShooting = false;
			StopShooting();
		}
		if (referencesManager.rotateType == RotateType.ROLLING)
		{
			referencesManager.rollingTr.Rotate(Vector3.Cross(Vector3.up, referencesManager.thisRb.velocity), referencesManager.thisRb.velocity.magnitude * 360f / ((float)Math.PI * 4f * referencesManager.thisTr.localScale.x) * Time.deltaTime, Space.World);
		}
	}

	private void FixedUpdate()
	{
		if (moving)
		{
			referencesManager.thisRb.AddForce(moveDir.normalized * referencesManager.gameUi_Manager.game_Gui.joystick.joystickMovement.GetInputValue() * referencesManager.statsManager.movementSpeed);
		}
		if (referencesManager.thisRb.velocity.magnitude > referencesManager.statsManager.maxVelocity)
		{
			referencesManager.thisRb.velocity = referencesManager.thisRb.velocity.normalized * referencesManager.statsManager.maxVelocity;
		}
		if (referencesManager.thisRb.position.x < 0f - referencesManager.gameValues_Manager.ReturnLevelBounds().x || referencesManager.thisRb.position.x > referencesManager.gameValues_Manager.ReturnLevelBounds().x || referencesManager.thisRb.position.z < 0f - referencesManager.gameValues_Manager.ReturnLevelBounds().z || referencesManager.thisRb.position.z > referencesManager.gameValues_Manager.ReturnLevelBounds().z)
		{
			positionVector = referencesManager.thisRb.position;
			velocityVector = referencesManager.thisRb.velocity;
			if (positionVector.x < 0f - referencesManager.gameValues_Manager.ReturnLevelBounds().x)
			{
				positionVector.x = 0f - referencesManager.gameValues_Manager.ReturnLevelBounds().x;
				velocityVector.x = 0f;
			}
			else if (positionVector.x > referencesManager.gameValues_Manager.ReturnLevelBounds().x)
			{
				positionVector.x = referencesManager.gameValues_Manager.ReturnLevelBounds().x;
				velocityVector.x = 0f;
			}
			if (positionVector.z < 0f - referencesManager.gameValues_Manager.ReturnLevelBounds().z)
			{
				positionVector.z = 0f - referencesManager.gameValues_Manager.ReturnLevelBounds().z;
				velocityVector.z = 0f;
			}
			else if (positionVector.z > referencesManager.gameValues_Manager.ReturnLevelBounds().z)
			{
				positionVector.z = referencesManager.gameValues_Manager.ReturnLevelBounds().z;
				velocityVector.z = 0f;
			}
			referencesManager.thisRb.position = positionVector;
			referencesManager.thisRb.velocity = velocityVector;
		}
	}

	public void Shoot()
	{
		if (referencesManager.upgradeManager.currentBaseUpgrade.cannonType == CannonType.NO_CANNONS)
		{
			return;
		}
		if (referencesManager.upgradeManager.currentBaseUpgrade.cannonType == CannonType.NORMAL_CANNONS)
		{
			if (referencesManager.shootManager.Shoot())
			{
				if (shootSoundFlag)
				{
					audioSource_fire.clip = shoot1;
				}
				else
				{
					audioSource_fire.clip = shoot2;
				}
				shootSoundFlag = !shootSoundFlag;
				audioSource_fire.Play();
			}
		}
		else if (referencesManager.upgradeManager.currentBaseUpgrade.cannonType == CannonType.MOB_GENERATING_CANNONS)
		{
			referencesManager.mobGeneratingManager.StartShooting();
		}
	}

	public void StopShooting()
	{
		if (referencesManager.upgradeManager.currentBaseUpgrade.cannonType == CannonType.MOB_GENERATING_CANNONS)
		{
			referencesManager.mobGeneratingManager.StopShooting();
		}
	}

	public void Revive()
	{
		referencesManager.statsManager.neverDie = true;
		StartCoroutine("ResetNeverDie");
		referencesManager.gameUi_Manager.game_Gui.joystick.joystickMovement.Reset();
		referencesManager.gameUi_Manager.game_Gui.joystick.joystickShoot.Reset();
		referencesManager.statsManager.ResetHealth();
		referencesManager.statsManager.ResetDead();
		referencesManager.upgradeManager.Revive();
		if (AllReferencesManager.isMulti)
		{
			SendInitToServer();
		}
	}

	public void InitializeValues()
	{
		referencesManager.statsManager.SetUpgradeLevels();
		referencesManager.statsManager.neverDie = true;
		StartCoroutine("ResetNeverDie");
		referencesManager.gameController.HittedMaxLevel(hitted: false);
		referencesManager.gameUi_Manager.game_Gui.joystick.joystickMovement.Reset();
		referencesManager.gameUi_Manager.game_Gui.joystick.joystickShoot.Reset();
		int level = referencesManager.upgradeManager.level;
		referencesManager.upgradeManager.Reset();
		referencesManager.statsManager.Reset();
		referencesManager.statsManager.ResetDead();
		referencesManager.upgradeManager.EarnExp(referencesManager.gameController.GetTotalExpForLevel((level - 1) / 2));
		LevelUp();
		if (AllReferencesManager.isMulti)
		{
			SendInitToServer();
		}
	}

	private void SendInitToServer()
	{
		string empty = string.Empty;
		if (referencesManager.upgradeManager.currentBaseUpgrade != null)
		{
			empty = referencesManager.upgradeManager.currentBaseUpgrade.name;
		}
		int buffID = -1;
		if (referencesManager.upgradeManager.currentBuff != null && referencesManager.upgradeManager.currentBuff.type != BuffType.NOTHING)
		{
			buffID = referencesManager.upgradeManager.currentBuff.ID;
		}
		referencesManager.multiplayerController.Send_Respawn(referencesManager.thisTr.position, referencesManager.thisTr.rotation.eulerAngles.y, (int)referencesManager.upgradeManager.exp, empty, buffID);
	}

	private void StopNeverDie()
	{
		StopCoroutine("ResetNeverDie");
		referencesManager.protection_Manager.StopProtection();
		referencesManager.statsManager.neverDie = false;
	}

	private IEnumerator ResetNeverDie()
	{
		referencesManager.protection_Manager.StartProtection();
		yield return delay;
		referencesManager.protection_Manager.StopProtection();
		referencesManager.statsManager.neverDie = false;
	}

	public void Die()
	{
		referencesManager.mobGeneratingManager.Stop();
		GameOverUI();
		referencesManager.gameUi_Manager.Score = (int)referencesManager.upgradeManager.exp;
		referencesManager.gameUi_Manager.OpenRatePopUp(referencesManager.upgradeManager.level);
		referencesManager.particles_Manager.PlayLoseParticle(referencesManager.thisTr.position);
		referencesManager.audio_Manager.Lose();
		base.gameObject.SetActive(value: false);
		ResetColor();
	}

	private void GameOverUI()
	{
		if (!AllReferencesManager.isMulti)
		{
			referencesManager.ui_Manager.GameOverBegin();
		}
		else
		{
			referencesManager.mpUi_Manager.GameOverBegin();
		}
	}

	public void SetExp(float exp)
	{
		referencesManager.gameUi_Manager.game_Gui.playerNameText.text = displayName + " (" + PrettyScore.BeautifyScore(exp) + ")";
	}

	public void LevelUp()
	{
		if (referencesManager.upgradeManager.level == 50)
		{
			referencesManager.gameController.HittedMaxLevel(hitted: true);
		}
		referencesManager.gameUi_Manager.game_Gui.expSlider.maxValue = (int)referencesManager.gameController.ExpPerLevel(referencesManager.upgradeManager.level);
		referencesManager.gameUi_Manager.game_Gui.levelText.text = "Level: " + referencesManager.upgradeManager.level;
	}

	public void SetUpMeshValues(Transform target)
	{
		thisMesh = target.GetComponent<MeshRenderer>();
		tweenDamage = target.GetComponent<DOTweenAnimation>();
		StartColor = thisMesh.material.color;
	}

	public void DamageTween()
	{
		ResetColor();
		tweenDamage.DORestart();
	}

	private void ResetColor()
	{
		thisMesh.material.color = StartColor;
	}
}
